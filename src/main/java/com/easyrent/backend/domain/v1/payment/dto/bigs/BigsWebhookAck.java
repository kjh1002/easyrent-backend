package com.easyrent.backend.domain.v1.payment.dto.bigs;

import lombok.Getter;

/**
 * 이체 결과 웹훅에 대한 테넌트(이지렌트) 응답 본문. 명세서 v1.0(2026-11-12)에서 본문은 필수가 아니며 성공 여부는 HTTP 상태로 전달한다 — code 는
 * 로그·디버깅용이다.
 */
@Getter
public class BigsWebhookAck {

  public static final String CODE_SUCCESS = "S000";
  public static final String CODE_PARAM_ERROR = "P001";
  public static final String CODE_REQUEST_ID_ERROR = "R001";
  public static final String CODE_SERVER_ERROR = "S999";

  private final String code;
  private final String message;

  private BigsWebhookAck(String code, String message) {
    this.code = code;
    this.message = message;
  }

  public static BigsWebhookAck success() {
    return new BigsWebhookAck(CODE_SUCCESS, "성공");
  }

  public static BigsWebhookAck paramError() {
    return new BigsWebhookAck(CODE_PARAM_ERROR, "파라미터 오류");
  }

  public static BigsWebhookAck requestIdError() {
    return new BigsWebhookAck(CODE_REQUEST_ID_ERROR, "requestId 유효성 오류");
  }

  public static BigsWebhookAck serverError() {
    return new BigsWebhookAck(CODE_SERVER_ERROR, "서버 오류");
  }
}
