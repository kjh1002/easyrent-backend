package com.zette.backend.global.service;

import com.zette.backend.global.exception.CustomException;
import com.zette.backend.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.stereotype.Service;

/**
 * 민감정보 암호화/복호화 서비스.
 *
 * <p>계좌번호 등 DB 저장 시 암호화, 조회 시 복호화. KeyRotationBatch와 연동.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EncryptionService {

  private final TextEncryptor textEncryptor;

  /** 현재 키 버전 (로테이션 시 증가) */
  public static final int CURRENT_KEY_VERSION = 1;

  /**
   * 평문을 암호화하여 저장용 문자열 반환.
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
      log.error("Encryption failed", e);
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
    } catch (Exception e) {
      log.error("Decryption failed", e);
      throw new CustomException(ErrorCode.INTERNAL_SERVER_ERROR);
    }
  }
}
