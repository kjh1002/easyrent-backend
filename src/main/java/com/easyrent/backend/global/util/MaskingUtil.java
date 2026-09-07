package com.easyrent.backend.global.util;

/** 개인정보 마스킹 유틸 - 이메일, 전화번호 */
public class MaskingUtil {

  private MaskingUtil() {}

  /** 이메일 마스킹: abc@naver.com → ab***@naver.com */
  public static String maskEmail(String email) {
    if (email == null || !email.contains("@")) {
      return "***";
    }
    String[] parts = email.split("@");
    String id = parts[0];
    int visibleLength = Math.min(2, id.length());
    return id.substring(0, visibleLength) + "***@" + parts[1];
  }

  /** 계좌번호 마스킹: 12345678901234 → ****-****-1234 (뒤 4자리 노출) */
  public static String maskAccountNumber(String accountNumber) {
    if (accountNumber == null || accountNumber.length() < 4) {
      return "****";
    }
    String digits = accountNumber.replaceAll("\\D", "");
    if (digits.length() < 4) {
      return "****";
    }
    return "****-****-" + digits.substring(digits.length() - 4);
  }

  /** 전화번호 마스킹: 01012345678 → 010-****-5678 */
  public static String maskPhone(String phone) {
    if (phone == null || phone.length() < 8) {
      return "***";
    }
    if (phone.contains("-")) {
      return phone.replaceAll("(\\d{3})-\\d{4}-(\\d{4})", "$1-****-$2");
    }
    return phone.substring(0, 3) + "-****-" + phone.substring(phone.length() - 4);
  }
}
