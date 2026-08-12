package com.easyrent.backend.global.alert;

import java.util.regex.Pattern;

/**
 * 슬랙으로 나가는 문자열에서 개인정보/비밀값을 걷어내는 유틸.
 *
 * <p>슬랙 채널은 로그 파일보다 접근 통제가 약하다(모바일 알림·검색·외부 공유). 그래서 알림 본문에는 <b>식별자만</b> 넣는 것이 원칙이고, 예외 메시지처럼 내용을
 * 통제할 수 없는 문자열은 반드시 이 유틸을 거친다.
 *
 * <p>처리 내용:
 *
 * <ol>
 *   <li>{@code password/token/secret/authorization/apikey} 등 비밀 키의 값을 통째로 제거
 *   <li>이메일 → {@code ***@도메인}
 *   <li>연속 숫자 10자리 이상(카드번호·계좌번호·전화번호·주민번호) → {@code [숫자마스킹]}
 *   <li>길이 상한(기본 200자) 절단
 * </ol>
 *
 * <p>마스킹은 "덜 남기는 쪽"으로 편향돼 있다 — 조사에 필요한 원본은 로그 파일에 남아 있고, 슬랙 알림은 "무슨 일이 났는지" 알리는 용도이므로 값이 잘려도 무방하다.
 */
public final class AlertSanitizer {

  /** 알림 본문에 넣는 자유 문자열 기본 상한. */
  public static final int DEFAULT_MAX_LENGTH = 200;

  /** key=value / key: value 형태의 비밀값. 값 전체를 지운다. */
  private static final Pattern SECRET_KV =
      Pattern.compile(
          "(?i)\\b(password|passwd|pwd|secret|token|authorization|auth|api[-_]?key|access[-_]?key|credential)\\b\\s*[=:]\\s*\\S+");

  /** Bearer/Basic 토큰. */
  private static final Pattern BEARER =
      Pattern.compile("(?i)\\b(bearer|basic)\\s+[A-Za-z0-9._\\-+/=]{8,}");

  private static final Pattern EMAIL =
      Pattern.compile("[A-Za-z0-9._%+-]+@([A-Za-z0-9.-]+\\.[A-Za-z]{2,})");

  /** 구분자(-, 공백) 포함 여부와 무관하게 숫자만 10자리 이상 이어지는 구간. */
  private static final Pattern LONG_DIGITS = Pattern.compile("(?<![0-9])[0-9]{10,}(?![0-9])");

  /** 하이픈/공백으로 끊긴 카드·계좌·전화번호 형태(1234-5678-9012 등). */
  private static final Pattern GROUPED_DIGITS =
      Pattern.compile("(?<![0-9])[0-9]{2,4}([- ][0-9]{2,4}){2,}(?![0-9])");

  private static final Pattern IPV4 =
      Pattern.compile("^(\\d{1,3})\\.(\\d{1,3})\\.\\d{1,3}\\.\\d{1,3}$");

  private AlertSanitizer() {}

  /** 기본 상한(200자)으로 정제. */
  public static String text(String value) {
    return text(value, DEFAULT_MAX_LENGTH);
  }

  /** 정제 후 {@code maxLength} 로 절단. null/공백은 {@code -} 로 정규화한다. */
  public static String text(String value, int maxLength) {
    if (value == null || value.isBlank()) {
      return "-";
    }
    String masked = SECRET_KV.matcher(value).replaceAll("$1=[비밀값]");
    masked = BEARER.matcher(masked).replaceAll("$1 [비밀값]");
    masked = EMAIL.matcher(masked).replaceAll("***@$1");
    masked = GROUPED_DIGITS.matcher(masked).replaceAll("[숫자마스킹]");
    masked = LONG_DIGITS.matcher(masked).replaceAll("[숫자마스킹]");
    masked = masked.strip();
    if (masked.length() > maxLength) {
      masked = masked.substring(0, maxLength) + "…";
    }
    return masked.isBlank() ? "-" : masked;
  }

  /**
   * 식별자용 경량 정제 — 비밀값/이메일은 지우되 <b>숫자는 보존</b>한다.
   *
   * <p>컨텍스트 블록에 넣는 값(결제ID·계약ID·주문번호·traceId)은 숫자 자체가 조사 단서라 {@link #text(String, int)} 의 숫자 마스킹을
   * 적용하면 쓸모가 없어진다. 대신 이 경로에는 <b>호출자가 PII 를 넣지 않을 책임</b>이 있다({@code SecurityAuditLogger} 와 같은 규약).
   * 통제 불가능한 문자열(예외 메시지·응답 본문)은 반드시 {@link #text(String, int)} 를 쓸 것.
   */
  public static String identifier(String value, int maxLength) {
    if (value == null || value.isBlank()) {
      return "-";
    }
    String masked = SECRET_KV.matcher(value).replaceAll("$1=[비밀값]");
    masked = BEARER.matcher(masked).replaceAll("$1 [비밀값]");
    masked = EMAIL.matcher(masked).replaceAll("***@$1");
    masked = masked.strip();
    if (masked.length() > maxLength) {
      masked = masked.substring(0, maxLength) + "…";
    }
    return masked.isBlank() ? "-" : masked;
  }

  /**
   * 클라이언트 IP 마스킹 — {@code 121.178.12.34} → {@code 121.178.*.*}.
   *
   * <p>대역(ISP/국가)까지는 남겨야 공격 패턴을 판단할 수 있고, 호스트 옥텟은 개인 식별로 이어질 수 있어 지운다. IPv6 는 앞 2블록만 남긴다.
   */
  public static String maskIp(String ip) {
    if (ip == null || ip.isBlank() || "-".equals(ip)) {
      return "-";
    }
    String trimmed = ip.trim();
    java.util.regex.Matcher m = IPV4.matcher(trimmed);
    if (m.matches()) {
      return m.group(1) + "." + m.group(2) + ".*.*";
    }
    if (trimmed.contains(":")) {
      String[] blocks = trimmed.split(":");
      if (blocks.length >= 2) {
        return blocks[0] + ":" + blocks[1] + ":*";
      }
    }
    return "*";
  }

  /** 슬랙 mrkdwn 특수문자 이스케이프. 링크 자동 변환/블록 깨짐 방지. */
  public static String escapeMrkdwn(String value) {
    if (value == null) {
      return "";
    }
    return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
  }
}
