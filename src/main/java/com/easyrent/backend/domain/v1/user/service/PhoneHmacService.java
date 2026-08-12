package com.easyrent.backend.domain.v1.user.service;

import java.nio.charset.StandardCharsets;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * 전화번호 HMAC 계산기.
 *
 * <p>탈퇴 이력의 재가입 탐지를 원본 전화번호가 아닌 비가역 HMAC 으로 수행하기 위한 유틸. 이 HMAC 을 {@code withdrawal_logs.phone_hmac}
 * 에 보관하면, 원본 전화번호(PII)를 파기(null 처리)한 뒤에도 다른 소셜 계정의 재가입을 탐지할 수 있다(PIPA).
 *
 * <p>키는 새 시크릿을 만들지 않고 기존 {@code jwt.secret} 을 재사용한다.
 */
@Service
public class PhoneHmacService {

  private static final String HMAC_ALGORITHM = "HmacSHA256";

  private final String hmacKey;

  public PhoneHmacService(@Value("${jwt.secret}") String hmacKey) {
    this.hmacKey = hmacKey;
  }

  /** 전화번호에서 숫자만 남긴 뒤 HmacSHA256(jwt.secret) → hex 소문자. */
  public String hmac(String phone) {
    String digits = phone == null ? "" : phone.replaceAll("\\D", "");
    try {
      Mac mac = Mac.getInstance(HMAC_ALGORITHM);
      mac.init(new SecretKeySpec(hmacKey.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
      byte[] raw = mac.doFinal(digits.getBytes(StandardCharsets.UTF_8));
      StringBuilder sb = new StringBuilder(raw.length * 2);
      for (byte b : raw) {
        sb.append(Character.forDigit((b >> 4) & 0xF, 16));
        sb.append(Character.forDigit(b & 0xF, 16));
      }
      return sb.toString();
    } catch (java.security.GeneralSecurityException e) {
      throw new IllegalStateException("HMAC 계산 실패", e);
    }
  }
}
