package com.easyrent.backend.domain.v1.user.service;

import com.easyrent.backend.domain.v1.user.entity.UserPhoneHmacListener;
import java.nio.charset.StandardCharsets;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * 전화번호 HMAC 계산기.
 *
 * <p>탈퇴 이력의 재가입 탐지를 원본 전화번호가 아닌 비가역 HMAC 으로 수행하기 위한 유틸. 이 HMAC 을 {@code withdrawal_logs.phone_hmac}
 * 에 보관하면, 원본 전화번호(PII)를 파기(null 처리)한 뒤에도 다른 소셜 계정의 재가입을 탐지할 수 있다(PIPA).
 *
 * <p>활성 회원의 중복가입 방지({@code users.phone_hmac} UNIQUE), 혜택 지급 이력({@code benefit_grants})에도 같은 HMAC 을
 * 쓴다.
 *
 * <p>키는 전용 {@code phone.hmac.secret}(환경변수 PHONE_HMAC_SECRET). JWT 서명키와 분리해 JWT 키 유출·교체가 번호 HMAC 에
 * 영향을 주지 않게 한다. 미설정 시에만 {@code jwt.secret} 으로 대체 — 키를 바꾸면 기존 HMAC 과 대조되지 않으므로 운영 중 교체는 금지.
 */
@Slf4j
@Service
public class PhoneHmacService {

  private static final String HMAC_ALGORITHM = "HmacSHA256";

  private final String hmacKey;
  private final String legacyKey;

  public PhoneHmacService(
      @Value("${phone.hmac.secret:}") String hmacKey, @Value("${jwt.secret}") String jwtSecret) {
    if (hmacKey == null || hmacKey.isBlank()) {
      log.warn(
          "[PhoneHmac] phone.hmac.secret(PHONE_HMAC_SECRET) 미설정 — jwt.secret 으로 대체. 운영에서는 전용 키를 설정하세요.");
      this.hmacKey = jwtSecret;
    } else {
      this.hmacKey = hmacKey;
    }
    this.legacyKey = jwtSecret;
    UserPhoneHmacListener.register(this);
  }

  /**
   * 탈퇴 로그 대조용 후보 — 현재 키와, 키 분리 이전 기록용 jwt.secret 키. 이전 키 기록은 탈퇴 후 1년이면 파기되므로 그 뒤엔 사실상 현재 키만 남는다.
   */
  public java.util.List<String> lookupHmacs(String phone) {
    String current = hmac(phone);
    String legacy = compute(legacyKey, phone);
    return current.equals(legacy) ? java.util.List.of(current) : java.util.List.of(current, legacy);
  }

  /** 전화번호에서 숫자만 남긴 뒤 HmacSHA256 → hex 소문자. */
  public String hmac(String phone) {
    return compute(hmacKey, phone);
  }

  private static String compute(String key, String phone) {
    String digits = phone == null ? "" : phone.replaceAll("\\D", "");
    try {
      Mac mac = Mac.getInstance(HMAC_ALGORITHM);
      mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), HMAC_ALGORITHM));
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
