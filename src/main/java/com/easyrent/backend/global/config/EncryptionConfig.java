package com.easyrent.backend.global.config;

import java.util.Arrays;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.encrypt.Encryptors;
import org.springframework.security.crypto.encrypt.TextEncryptor;

/**
 * 계좌번호 등 민감정보 암호화 설정.
 *
 * <p>Spring Security Crypto 기반 AES-256-GCM 암호화. 키 로테이션 시 KeyRotationBatch에서 재암호화.
 *
 * <p>이전 키와 예전 CBC 형식 데이터의 복호화는 EncryptionService 가 맡는다. salt 는 모든 키가 공유하므로 절대 변경하면 안 된다.
 */
@Configuration
public class EncryptionConfig {

  private final Environment environment;

  @Value("${encryption.key:}")
  private String encryptionKey;

  @Value("${encryption.salt:}")
  private String encryptionSalt;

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
    return Encryptors.delux(encryptionKey, encryptionSalt);
  }

  private boolean isProdProfile() {
    return Arrays.asList(environment.getActiveProfiles()).contains("prod");
  }
}
