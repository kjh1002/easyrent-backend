package com.easyrent.backend.domain.v1.payment.dto.bigs;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 빅스페이먼츠 → 이지렌트 이체 결과 웹훅 요청. */
@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class BigsWebhookRequest {

  /** 이체 등록 API 응답으로 받은 요청 ID. */
  private String requestId;

  /** 실제 이체 결과 목록. */
  private List<Item> data;

  @Getter
  @Setter
  @NoArgsConstructor
  @JsonIgnoreProperties(ignoreUnknown = true)
  public static class Item {

    public static final String STATUS_SUCCESS = "success";
    public static final String STATUS_FAIL = "fail";

    /** success 또는 fail. */
    private String status;

    /** 이체 확인증 조회에 사용할 거래 ID. */
    private String transferTransactionId;

    /** 등록 시 전달한 clientNote(= 결제 orderId). 등록 시 값이 없었으면 빈 문자열. */
    private String clientNote;

    /** 성공 또는 실패 사유. */
    private String description;

    public boolean isSuccess() {
      return STATUS_SUCCESS.equalsIgnoreCase(status);
    }
  }
}
