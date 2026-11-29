package com.easyrent.backend.global.service;

import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.encrypt.Encryptors;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.stereotype.Service;

/**
 * 민감정보 암호화/복호화 서비스.
 *
 * <p>계좌번호 등 DB 저장 시 암호화, 조회 시 복호화.
 *
 * <p><b>복호화 순서</b>: 암호화는 항상 현재 키의 AES-256-GCM 으로 한다. 현재 키는 OCI KMS 를 쓰면 KMS 로 푼 데이터 키, 아니면 {@code
 * encryption.key} 다. 복호화는 현재 키 GCM → encryption.key GCM → 이전 키 GCM → encryption.key CBC → 이전 키 CBC
 * 순으로 시도한다. GCM 은 인증 태그가 맞지 않으면 반드시 실패하므로 앞 단계가 다른 형식의 데이터를 잘못 풀어내는 일이 없다. CBC 는 예전에 저장된 데이터를 읽기 위한
 * 것으로, KeyRotationBatch 가 전부 GCM 으로 다시 암호화하면 더는 쓰이지 않는다.
 */
@Slf4j
@Service
public class EncryptionService {

  private final TextEncryptor textEncryptor;

  /** 현재 키 GCM 으로 풀리지 않을 때 차례로 시도하는 복호화기. */
  private final List<TextEncryptor> fallbackDecryptors = new ArrayList<>();

  private final boolean hasPreviousKey;

  /** 현재 키 버전. 키 교체 시 운영자가 ENCRYPTION_KEY_VERSION 을 1 증가시킨다. */
  private final int currentKeyVersion;

  public EncryptionService(
      TextEncryptor textEncryptor,
      @Value("${encryption.key:}") String key,
      @Value("${encryption.salt:}") String salt,
      @Value("${encryption.previous-key:}") String previousKey,
      @Value("${encryption.key-version:1}") int currentKeyVersion) {
    this.textEncryptor = textEncryptor;
    this.currentKeyVersion = currentKeyVersion;
    boolean configured = key != null && !key.isBlank() && salt != null && !salt.isBlank();
    this.hasPreviousKey = configured && previousKey != null && !previousKey.isBlank();
    if (configured) {
      fallbackDecryptors.add(Encryptors.delux(key, salt));
    }
    if (hasPreviousKey) {
      fallbackDecryptors.add(Encryptors.delux(previousKey, salt));
    }
    if (configured) {
      fallbackDecryptors.add(Encryptors.text(key, salt));
    }
    if (hasPreviousKey) {
      fallbackDecryptors.add(Encryptors.text(previousKey, salt));
    }
  }

  /** 현재 암호화 키 버전. 신규/재암호화 데이터에 기록한다. */
  public int getCurrentKeyVersion() {
    return currentKeyVersion;
  }

  /** 이전 키가 설정되어 있는지 여부(로테이션 진행 중 여부 판단용). */
  public boolean hasPreviousKey() {
    return hasPreviousKey;
  }

  /**
   * 평문을 암호화하여 저장용 문자열 반환. 항상 현재 키를 사용한다.
   *
   * @param plainText 평문 (계좌번호 등)
   * @return 암호화된 문자열 (hex-encoded)
   */
  public String encrypt(String plainText) {
    if (plainText == null || plainText.isBlank()) {
      return null;
    }
    try {
      return textEncryptor.encrypt(plainText);
    } catch (Exception e) {
      log.error("Encryption failed: {}", e.getClass().getSimpleName());
      throw new CustomException(ErrorCode.INTERNAL_SERVER_ERROR);
    }
  }

  /**
   * 암호화된 문자열을 복호화하여 평문 반환.
   *
   * @param encryptedText 암호화된 문자열
   * @return 평문
   */
  public String decrypt(String encryptedText) {
    if (encryptedText == null || encryptedText.isBlank()) {
      return null;
    }
    try {
      return textEncryptor.decrypt(encryptedText);
    } catch (Exception currentKeyFailure) {
      for (TextEncryptor fallback : fallbackDecryptors) {
        try {
          return fallback.decrypt(encryptedText);
        } catch (Exception ignored) {
          continue;
        }
      }
      log.error("Decryption failed: {}", currentKeyFailure.getClass().getSimpleName());
      throw new CustomException(ErrorCode.INTERNAL_SERVER_ERROR);
    }
  }
}
