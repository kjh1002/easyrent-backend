package com.easyrent.backend.global.config;

import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.encrypt.Encryptors;
import org.springframework.security.crypto.encrypt.TextEncryptor;

/**
 * 계좌번호 등 민감정보 암호화 설정.
 *
 * <p>Spring Security Crypto 기반 AES-256 암호화. 키 로테이션 시 KeyRotationBatch에서 재암호화.
 *
 * <p>이중키: {@code encryption.key}(현재 키)로 암호화하고, {@code encryption.previous-key}가 설정된 동안에는 구키로 암호화된
 * 데이터도 복호화할 수 있다(EncryptionService 참고). salt 는 두 키가 공유하므로 절대 변경하면 안 된다.
 */
@Configuration
public class EncryptionConfig {

  private final Environment environment;

  @Value("${encryption.key:}")
  private String encryptionKey;

  @Value("${encryption.salt:}")
  private String encryptionSalt;

  @Value("${encryption.previous-key:}")
  private String previousEncryptionKey;

  public EncryptionConfig(Environment environment) {
    this.environment = environment;
  }

  @Bean
  @Primary
  public TextEncryptor textEncryptor() {
    if (encryptionKey == null
        || encryptionKey.isBlank()
        || encryptionSalt == null
        || encryptionSalt.isBlank()) {
      // prod 에서 키/솔트 누락 시 조용히 평문 저장하는 사고를 막기 위해 기동 실패.
      if (isProdProfile()) {
        throw new IllegalStateException(
            "encryption.key/encryption.salt 가 설정되지 않았습니다. prod 프로파일에서는 평문 폴백을 허용하지 않습니다.");
      }
      // dev 등 비prod 환경: 키 미설정 시 no-op (평문)
      return Encryptors.noOpText();
    }
    return Encryptors.text(encryptionKey, encryptionSalt);
  }

  /**
   * 이전 키 복호화 전용 TextEncryptor.
   *
   * <p>{@code encryption.previous-key} 가 비어있지 않을 때만 빈으로 등록된다(그 외에는 아예 등록되지 않으므로 주입부에서
   * ObjectProvider 로 안전하게 받는다). 로테이션 마이그레이션이 끝나면 시크릿에서 previous-key 를 제거해 이 빈을 없앤다.
   *
   * <p>salt 는 현재 키와 동일한 값을 사용한다. salt 를 바꾸면 구키 데이터 복호화가 불가능해진다.
   */
  @Bean("previousTextEncryptor")
  @ConditionalOnExpression("'${encryption.previous-key:}'.trim() != ''")
  public TextEncryptor previousTextEncryptor() {
    if (encryptionSalt == null || encryptionSalt.isBlank()) {
      throw new IllegalStateException("encryption.previous-key 가 설정되었으나 encryption.salt 가 없습니다.");
    }
    return Encryptors.text(previousEncryptionKey, encryptionSalt);
  }

  private boolean isProdProfile() {
    return Arrays.asList(environment.getActiveProfiles()).contains("prod");
  }
}
