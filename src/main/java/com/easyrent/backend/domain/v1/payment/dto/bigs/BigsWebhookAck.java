package com.easyrent.backend.domain.v1.payment.dto.bigs;

import lombok.Getter;

/**
 * 이체 결과 웹훅에 대한 테넌트(이지렌트) 응답. 빅스는 HTTP 200 + code=S000 일 때만 웹훅 성공으로 기록하므로, 처리 실패여도 HTTP 200 으로 내려주고
 * code 로 구분한다.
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
