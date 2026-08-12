package com.easyrent.backend.global.util;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.stereotype.Component;

/**
 * TOTP(RFC 6238) — Google Authenticator 호환. 외부 라이브러리 없이 HmacSHA1 + base32 로 구현.
 *
 * <p>30초 스텝, 6자리, 검증 시 시계 오차 보정을 위해 ±1 스텝 허용.
 */
@Component
public class TotpService {

  private static final int TIME_STEP_SECONDS = 30;
  private static final int DIGITS = 6;
  private static final int WINDOW = 1; // ±1 스텝
  private static final String BASE32_ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
  private final SecureRandom random = new SecureRandom();

  /** 20바이트 랜덤 → base32 시크릿(160bit). */
  public String generateSecret() {
    byte[] bytes = new byte[20];
    random.nextBytes(bytes);
    return base32Encode(bytes);
  }

  /** 인증앱 등록용 otpauth URL. */
  public String buildOtpAuthUrl(String issuer, String accountName, String secret) {
    String label =
        URLEncoder.encode(issuer + ":" + accountName, StandardCharsets.UTF_8).replace("+", "%20");
    String iss = URLEncoder.encode(issuer, StandardCharsets.UTF_8).replace("+", "%20");
    return "otpauth://totp/"
        + label
        + "?secret="
        + secret
        + "&issuer="
        + iss
        + "&algorithm=SHA1&digits="
        + DIGITS
        + "&period="
        + TIME_STEP_SECONDS;
  }

  /** 현재 시각 기준 코드 검증(±WINDOW 스텝 허용). code 는 "123456" 형식. */
  public boolean verify(String secret, String code) {
    if (secret == null || code == null) return false;
    String normalized = code.trim().replaceAll("\\s", "");
    if (!normalized.matches("\\d{" + DIGITS + "}")) return false;
    long currentStep = System.currentTimeMillis() / 1000L / TIME_STEP_SECONDS;
    byte[] key;
    try {
      key = base32Decode(secret);
    } catch (Exception e) {
      return false;
    }
    for (int w = -WINDOW; w <= WINDOW; w++) {
      if (constantTimeEquals(generate(key, currentStep + w), normalized)) {
        return true;
      }
    }
    return false;
  }

  private String generate(byte[] key, long step) {
    byte[] data = new byte[8];
    long value = step;
    for (int i = 7; i >= 0; i--) {
      data[i] = (byte) (value & 0xFF);
      value >>= 8;
    }
    try {
      Mac mac = Mac.getInstance("HmacSHA1");
      mac.init(new SecretKeySpec(key, "HmacSHA1"));
      byte[] hash = mac.doFinal(data);
      int offset = hash[hash.length - 1] & 0x0F;
      int binary =
          ((hash[offset] & 0x7F) << 24)
              | ((hash[offset + 1] & 0xFF) << 16)
              | ((hash[offset + 2] & 0xFF) << 8)
              | (hash[offset + 3] & 0xFF);
      int otp = binary % (int) Math.pow(10, DIGITS);
      return String.format("%0" + DIGITS + "d", otp);
    } catch (Exception e) {
      return "";
    }
  }

  private static boolean constantTimeEquals(String a, String b) {
    if (a.length() != b.length()) return false;
    int result = 0;
    for (int i = 0; i < a.length(); i++) {
      result |= a.charAt(i) ^ b.charAt(i);
    }
    return result == 0;
  }

  private static String base32Encode(byte[] data) {
    StringBuilder sb = new StringBuilder();
    int buffer = 0;
    int bitsLeft = 0;
    for (byte b : data) {
      buffer = (buffer << 8) | (b & 0xFF);
      bitsLeft += 8;
      while (bitsLeft >= 5) {
        int index = (buffer >> (bitsLeft - 5)) & 0x1F;
        bitsLeft -= 5;
        sb.append(BASE32_ALPHABET.charAt(index));
      }
    }
    if (bitsLeft > 0) {
      int index = (buffer << (5 - bitsLeft)) & 0x1F;
      sb.append(BASE32_ALPHABET.charAt(index));
    }
    return sb.toString();
  }

  private static byte[] base32Decode(String s) {
    String clean = s.trim().replaceAll("=+$", "").toUpperCase().replaceAll("\\s", "");
    int bits = 0;
    int buffer = 0;
    java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
    for (char c : clean.toCharArray()) {
      int val = BASE32_ALPHABET.indexOf(c);
      if (val < 0) throw new IllegalArgumentException("invalid base32");
      buffer = (buffer << 5) | val;
      bits += 5;
      if (bits >= 8) {
        out.write((buffer >> (bits - 8)) & 0xFF);
        bits -= 8;
      }
    }
    return out.toByteArray();
  }
}
