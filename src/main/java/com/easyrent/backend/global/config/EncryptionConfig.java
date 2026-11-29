package com.easyrent.backend.global.config;

import java.util.Arrays;
import org.springframework.beans.factory.SmartInitializingSingleton;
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
public class EncryptionConfig implements SmartInitializingSingleton {

  private final Environment environment;

  @Value("${encryption.key:}")
  private String encryptionKey;

  @Value("${encryption.salt:}")
  private String encryptionSalt;

  private final KmsDataKey kmsDataKey;
  private TextEncryptor kmsEncryptor;

  public EncryptionConfig(Environment environment, KmsDataKey kmsDataKey) {
    this.environment = environment;
    this.kmsDataKey = kmsDataKey;
  }

  @Bean
  @Primary
  public TextEncryptor textEncryptor() {
    if (kmsDataKey.isEnabled()) {
      if (encryptionSalt == null || encryptionSalt.isBlank()) {
        throw new IllegalStateException("encryption.salt 가 설정되지 않았습니다.");
      }
      return new TextEncryptor() {
        @Override
        public String encrypt(String text) {
          return kmsEncryptor().encrypt(text);
        }

        @Override
        public String decrypt(String encryptedText) {
          return kmsEncryptor().decrypt(encryptedText);
        }
      };
    }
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

  private synchronized TextEncryptor kmsEncryptor() {
    if (kmsEncryptor == null) {
      kmsEncryptor = Encryptors.delux(kmsDataKey.resolve(), encryptionSalt);
    }
    return kmsEncryptor;
  }

  /** 마이그레이션까지 끝난 뒤 KMS 데이터 키를 미리 풀어, 실패하면 요청을 받기 전에 기동을 멈춘다. */
  @Override
  public void afterSingletonsInstantiated() {
    if (kmsDataKey.isEnabled()) {
      kmsEncryptor();
    }
  }

  private boolean isProdProfile() {
    return Arrays.asList(environment.getActiveProfiles()).contains("prod");
  }
}
