package com.easyrent.backend.global.alert;

/**
 * 알림 심각도. 슬랙 attachment 색상과 머리글 이모지를 함께 들고 있다.
 *
 * <p>색상은 슬랙 기본 팔레트를 따른다 — 한 채널에 여러 종류가 섞여도 색만 보고 심각도를 구분할 수 있어야 한다.
 */
public enum AlertLevel {

  /** 즉시 대응이 필요한 장애 — 애플리케이션 ERROR, DB/Redis 연결 끊김, 결제 승인 실패. */
  CRITICAL("🔴", "#e01e5a"),

  /** 서비스는 살아 있으나 확인이 필요한 상태 — 5xx 응답, 디스크 임계 초과, 로그 업로드 실패. */
  WARN("🟠", "#ff9500"),

  /** 정보성 — 기동 완료, 연동 테스트. */
  INFO("🔵", "#36a64f"),

  /** 보안 이벤트 — 관리자 로그인 실패 급증(계정 잠금). */
  SECURITY("🟡", "#ecb22e"),

  /** 외부 연동 실패 — Gemini OCR, PG, 알림톡. 우리 쪽 코드 문제가 아닐 수 있어 별도 색으로 구분한다. */
  EXTERNAL("⚫", "#616061"),

  /** 프로세스 수명주기 — 비정상 종료 감지. */
  LIFECYCLE("🟣", "#9b30ff");

  private final String emoji;
  private final String color;

  AlertLevel(String emoji, String color) {
    this.emoji = emoji;
    this.color = color;
  }

  public String emoji() {
    return emoji;
  }

  public String color() {
    return color;
  }
}
