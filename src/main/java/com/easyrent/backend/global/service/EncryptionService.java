package com.easyrent.backend.global.service;

import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.stereotype.Service;

/**
 * 민감정보 암호화/복호화 서비스.
 *
 * <p>계좌번호 등 DB 저장 시 암호화, 조회 시 복호화.
 *
 * <p><b>이중키 정책</b>: 암호화는 항상 현재 키({@code encryption.key})로 한다. 복호화는 현재 키로 먼저 시도하고, 실패하면 이전 키({@code
 * encryption.previous-key}, 설정된 경우)로 재시도한다. 덕분에 키를 교체해도 기존 데이터를 읽을 수 있고, KeyRotationBatch 가 백그라운드로
 * 현재 키 재암호화를 진행한다. 마이그레이션이 끝나면 previous-key 를 제거한다.
 */
@Slf4j
@Service
public class EncryptionService {

  private final TextEncryptor textEncryptor;

  /** 이전 키 복호화기. previous-key 미설정 시 null. */
  private final TextEncryptor previousTextEncryptor;

  /** 현재 키 버전. 키 교체 시 운영자가 ENCRYPTION_KEY_VERSION 을 1 증가시킨다. */
  private final int currentKeyVersion;

  public EncryptionService(
      TextEncryptor textEncryptor,
      @Qualifier("previousTextEncryptor")
          ObjectProvider<TextEncryptor> previousTextEncryptorProvider,
      @Value("${encryption.key-version:1}") int currentKeyVersion) {
    this.textEncryptor = textEncryptor;
    this.previousTextEncryptor = previousTextEncryptorProvider.getIfAvailable();
    this.currentKeyVersion = currentKeyVersion;
  }

  /** 현재 암호화 키 버전. 신규/재암호화 데이터에 기록한다. */
  public int getCurrentKeyVersion() {
    return currentKeyVersion;
  }

  /** 이전 키가 설정되어 있는지 여부(로테이션 진행 중 여부 판단용). */
  public boolean hasPreviousKey() {
    return previousTextEncryptor != null;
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
   * 암호화된 문자열을 복호화하여 평문 반환. 현재 키 → (실패 시) 이전 키 순으로 시도한다.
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
      // 구키로 암호화된 데이터일 수 있으므로 이전 키로 재시도. 평문/키/암호문은 로깅하지 않는다.
      if (previousTextEncryptor != null) {
        try {
          return previousTextEncryptor.decrypt(encryptedText);
        } catch (Exception previousKeyFailure) {
          log.error(
              "Decryption failed with both current and previous key: {}",
              previousKeyFailure.getClass().getSimpleName());
          throw new CustomException(ErrorCode.INTERNAL_SERVER_ERROR);
        }
      }
      log.error("Decryption failed: {}", currentKeyFailure.getClass().getSimpleName());
      throw new CustomException(ErrorCode.INTERNAL_SERVER_ERROR);
    }
  }
}
