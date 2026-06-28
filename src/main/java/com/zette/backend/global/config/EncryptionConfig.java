package com.zette.backend.global.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.encrypt.Encryptors;
import org.springframework.security.crypto.encrypt.TextEncryptor;

/**
 * 계좌번호 등 민감정보 암호화 설정.
 *
 * <p>Spring Security Crypto 기반 AES-256 암호화. 키 로테이션 시 KeyRotationBatch에서 재암호화.
 */
@Configuration
public class EncryptionConfig {

  @Value("${encryption.key:}")
  private String encryptionKey;

  @Value("${encryption.salt:}")
  private String encryptionSalt;

  @Bean
  public TextEncryptor textEncryptor() {
    if (encryptionKey == null
        || encryptionKey.isBlank()
        || encryptionSalt == null
        || encryptionSalt.isBlank()) {
      // dev 환경: 키 미설정 시 no-op (평문)
      return Encryptors.noOpText();
    }
    return Encryptors.text(encryptionKey, encryptionSalt);
  }
}
