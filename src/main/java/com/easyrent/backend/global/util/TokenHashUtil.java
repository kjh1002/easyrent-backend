package com.easyrent.backend.global.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

/**
 * 토큰(리프레시 토큰 등) 저장용 단방향 해시 유틸.
 *
 * <p>refresh token 원문(JWT)을 DB 에 평문 저장하지 않고 SHA-256 hex 로만 저장한다. 검증 시 클라가 준 원문을 같은 방식으로 해시해 비교한다.
 * 원문은 여전히 JWT 라 만료/서명 검증은 별도로 수행된다.
 */
public final class TokenHashUtil {

  private TokenHashUtil() {}

  /** 입력 문자열을 SHA-256 해시 후 소문자 hex 로 반환. null 이면 null. */
  public static String sha256Hex(String value) {
    if (value == null) {
      return null;
    }
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
      StringBuilder sb = new StringBuilder(hash.length * 2);
      for (byte b : hash) {
        sb.append(Character.forDigit((b >> 4) & 0xF, 16));
        sb.append(Character.forDigit(b & 0xF, 16));
      }
      return sb.toString();
    } catch (NoSuchAlgorithmException e) {
      // SHA-256 은 모든 JVM 에서 보장되므로 실질적으로 도달 불가.
      throw new IllegalStateException("SHA-256 not available", e);
    }
  }
}
