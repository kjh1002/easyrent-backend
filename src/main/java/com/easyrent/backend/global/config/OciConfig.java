package com.easyrent.backend.global.config;

import com.oracle.bmc.ConfigFileReader;
import com.oracle.bmc.auth.BasicAuthenticationDetailsProvider;
import com.oracle.bmc.auth.ConfigFileAuthenticationDetailsProvider;
import com.oracle.bmc.auth.InstancePrincipalsAuthenticationDetailsProvider;
import com.oracle.bmc.auth.SimpleAuthenticationDetailsProvider;
import com.oracle.bmc.objectstorage.ObjectStorage;
import com.oracle.bmc.objectstorage.ObjectStorageClient;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;

/**
 * OCI Object Storage 클라이언트 설정.
 *
 * <p>운영은 {@code oci.config.auth=instance_principal} — 서버에 키 파일을 두지 않고 VM 자체 자격(임시 토큰)으로 인증한다. 권한은
 * OCI 정책(easyrent-instances)이 계약서·로그 버킷으로만 한정한다. 로컬 개발은 기본값 api_key.
 */
@Slf4j
@Configuration
public class OciConfig {

  @Value("${oci.config.fingerprint:}")
  private String fingerprint;

  @Value("${oci.config.tenancy:}")
  private String tenancy;

  @Value("${oci.config.user:}")
  private String user;

  @Value("${oci.config.region:ap-chuncheon-1}")
  private String region;

  @Value("${oci.config.key-file:}")
  private String keyFile;

  @Value("${oci.config.auth:api_key}")
  private String auth;

  @Bean
  public BasicAuthenticationDetailsProvider authenticationDetailsProvider() throws Exception {
    if ("instance_principal".equalsIgnoreCase(auth)) {
      log.info("OCI 인증: 인스턴스 자격(키 파일 없음)");
      return InstancePrincipalsAuthenticationDetailsProvider.builder().build();
    }
    if (fingerprint == null
        || fingerprint.isBlank()
        || tenancy == null
        || tenancy.isBlank()
        || user == null
        || user.isBlank()) {
      log.warn("OCI config incomplete - trying default config file");
      try {
        return new ConfigFileAuthenticationDetailsProvider(ConfigFileReader.parseDefault());
      } catch (Exception e) {
        log.error("OCI config file not found. Set oci.config.* in application.properties");
        throw e;
      }
    }

    String privateKeyContent = loadPrivateKey(keyFile);
    Supplier<InputStream> keySupplier =
        () -> new ByteArrayInputStream(privateKeyContent.getBytes(StandardCharsets.UTF_8));
    return SimpleAuthenticationDetailsProvider.builder()
        .tenantId(tenancy)
        .userId(user)
        .fingerprint(fingerprint)
        .privateKeySupplier(keySupplier)
        .build();
  }

  @Bean
  public ObjectStorage objectStorageClient(BasicAuthenticationDetailsProvider provider) {
    return ObjectStorageClient.builder()
        .region(com.oracle.bmc.Region.fromRegionId(region))
        .build(provider);
  }

  private String loadPrivateKey(String keyFileConfig) throws Exception {
    if (keyFileConfig == null || keyFileConfig.isBlank()) {
      throw new IllegalStateException("oci.config.key-file is required");
    }

    Resource resource = new DefaultResourceLoader().getResource(keyFileConfig);

    if (!resource.exists()) {
      throw new java.io.FileNotFoundException("설정된 경로에 키 파일이 없습니다: " + keyFileConfig);
    }

    try (InputStream is = resource.getInputStream()) {
      return new String(is.readAllBytes(), StandardCharsets.UTF_8);
    }
  }
}
