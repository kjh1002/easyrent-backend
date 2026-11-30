package com.easyrent.backend.global.config;

import com.oracle.bmc.auth.BasicAuthenticationDetailsProvider;
import com.oracle.bmc.http.client.jersey3.ApacheClientProperties;
import com.oracle.bmc.keymanagement.KmsCryptoClient;
import com.oracle.bmc.keymanagement.model.DecryptDataDetails;
import com.oracle.bmc.keymanagement.model.GenerateKeyDetails;
import com.oracle.bmc.keymanagement.model.KeyShape;
import com.oracle.bmc.keymanagement.requests.DecryptRequest;
import com.oracle.bmc.keymanagement.requests.GenerateDataEncryptionKeyRequest;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.apache.http.config.RegistryBuilder;
import org.apache.http.conn.DnsResolver;
import org.apache.http.conn.socket.ConnectionSocketFactory;
import org.apache.http.conn.ssl.SSLConnectionSocketFactory;
import org.apache.http.impl.conn.PoolingHttpClientConnectionManager;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * OCI KMS 봉투 암호화의 데이터 키 공급자.
 *
 * <p>마스터 키는 OCI Vault(HSM) 밖으로 나오지 않는다. 데이터 키는 마스터 키로 감싼 형태로만 {@code app_settings} 에 저장하고, 기동할 때 한
 * 번 KMS 로 풀어 메모리에만 둔다. 감싼 키가 아직 없으면 KMS 에서 새로 만들어 저장한다. {@code encryption.kms.key-id} 가 비어 있으면 쓰지
 * 않는다.
 */
@Slf4j
@Component
public class KmsDataKey {

  static final String SETTING_KEY = "encryption_wrapped_dek";

  private static final int ATTEMPTS = 5;
  private static final long RETRY_DELAY_MILLIS = 12_000L;

  private final JdbcTemplate jdbcTemplate;
  private final BasicAuthenticationDetailsProvider authProvider;
  private final String keyId;
  private final String cryptoEndpoint;

  public KmsDataKey(
      JdbcTemplate jdbcTemplate,
      BasicAuthenticationDetailsProvider authProvider,
      @Value("${encryption.kms.key-id:}") String keyId,
      @Value("${encryption.kms.crypto-endpoint:}") String cryptoEndpoint) {
    this.jdbcTemplate = jdbcTemplate;
    this.authProvider = authProvider;
    this.keyId = keyId;
    this.cryptoEndpoint = cryptoEndpoint;
  }

  public boolean isEnabled() {
    return keyId != null && !keyId.isBlank();
  }

  /**
   * KMS 로 푼 데이터 키(base64). KMS 미사용이면 null. 실패하면 간격을 두고 다시 시도하고, 끝내 실패하면 예외로 기동을 막는다. DNS 가 Vault
   * 주소를 못 찾는 경우는 {@link KmsDnsResolver} 가 권한 네임서버에 직접 물어 넘긴다.
   */
  public String resolve() {
    if (!isEnabled()) {
      return null;
    }
    return withRetry(this::resolveOnce, ATTEMPTS, RETRY_DELAY_MILLIS);
  }

  static <T> T withRetry(Supplier<T> action, int attempts, long delayMillis) {
    RuntimeException last = null;
    for (int attempt = 1; attempt <= attempts; attempt++) {
      try {
        return action.get();
      } catch (RuntimeException e) {
        last = e;
        log.warn("OCI KMS 데이터 키 풀기 실패 {}/{}: {}", attempt, attempts, e.getMessage());
        if (attempt < attempts) {
          try {
            Thread.sleep(delayMillis);
          } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            break;
          }
        }
      }
    }
    throw last;
  }

  private String resolveOnce() {
    try (KmsCryptoClient client = newClient()) {
      String key =
          resolve(
              this::loadWrapped,
              this::saveWrappedIfAbsent,
              () -> generateWrapped(client),
              wrapped -> unwrap(client, wrapped));
      log.info("암호화 데이터 키를 OCI KMS 로 풀었습니다.");
      return key;
    }
  }

  public String verify() {
    if (!isEnabled()) {
      return "KMS 미사용";
    }
    return withRetry(
        () -> {
          try (KmsCryptoClient client = newClient()) {
            return verify(this::loadWrapped, wrapped -> unwrap(client, wrapped));
          }
        },
        ATTEMPTS,
        RETRY_DELAY_MILLIS);
  }

  static String verify(Supplier<String> load, Function<String, String> unwrap) {
    String wrapped = load.get();
    if (wrapped == null) {
      return "감싼 데이터 키가 아직 없음(첫 기동 때 생성)";
    }
    String key = unwrap.apply(wrapped);
    if (key == null || key.isBlank()) {
      throw new IllegalStateException("OCI KMS 가 빈 데이터 키를 돌려주었습니다.");
    }
    return "데이터 키 풀기 성공";
  }

  private KmsCryptoClient newClient() {
    return KmsCryptoClient.builder()
        .endpoint(cryptoEndpoint)
        .additionalClientConfigurator(
            builder ->
                builder.property(
                    ApacheClientProperties.CONNECTION_MANAGER,
                    connectionManager(new KmsDnsResolver())))
        .build(authProvider);
  }

  static PoolingHttpClientConnectionManager connectionManager(DnsResolver dnsResolver) {
    return new PoolingHttpClientConnectionManager(
        RegistryBuilder.<ConnectionSocketFactory>create()
            .register("https", SSLConnectionSocketFactory.getSocketFactory())
            .build(),
        dnsResolver);
  }

  static String resolve(
      Supplier<String> load,
      Consumer<String> saveIfAbsent,
      Supplier<String> generate,
      Function<String, String> unwrap) {
    String wrapped = load.get();
    if (wrapped == null) {
      saveIfAbsent.accept(generate.get());
      wrapped = load.get();
    }
    String key = unwrap.apply(wrapped);
    if (key == null || key.isBlank()) {
      throw new IllegalStateException("OCI KMS 가 빈 데이터 키를 돌려주었습니다.");
    }
    return key;
  }

  private String loadWrapped() {
    List<String> rows =
        jdbcTemplate.queryForList(
            "SELECT setting_value FROM app_settings WHERE setting_key = ?",
            String.class,
            SETTING_KEY);
    return rows.isEmpty() ? null : rows.get(0);
  }

  private void saveWrappedIfAbsent(String wrapped) {
    jdbcTemplate.update(
        "INSERT INTO app_settings (setting_key, setting_value) VALUES (?, ?) "
            + "ON DUPLICATE KEY UPDATE setting_value = setting_value",
        SETTING_KEY,
        wrapped);
  }

  private String generateWrapped(KmsCryptoClient client) {
    return client
        .generateDataEncryptionKey(
            GenerateDataEncryptionKeyRequest.builder()
                .generateKeyDetails(
                    GenerateKeyDetails.builder()
                        .keyId(keyId)
                        .includePlaintextKey(false)
                        .keyShape(
                            KeyShape.builder().algorithm(KeyShape.Algorithm.Aes).length(32).build())
                        .build())
                .build())
        .getGeneratedKey()
        .getCiphertext();
  }

  private String unwrap(KmsCryptoClient client, String wrapped) {
    return client
        .decrypt(
            DecryptRequest.builder()
                .decryptDataDetails(
                    DecryptDataDetails.builder().keyId(keyId).ciphertext(wrapped).build())
                .build())
        .getDecryptedData()
        .getPlaintext();
  }
}
