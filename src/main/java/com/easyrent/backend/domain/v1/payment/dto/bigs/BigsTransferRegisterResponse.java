package com.easyrent.backend.domain.v1.payment.dto.bigs;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 빅스페이먼츠 다중/예약 이체 등록 응답. */
@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class BigsTransferRegisterResponse {

  private BigsResult result;
  private Payload payload;

  public boolean isSuccess() {
    return result != null
        && result.isSuccess()
        && payload != null
        && payload.getRequestId() != null;
  }

  @Getter
  @Setter
  @NoArgsConstructor
  @JsonIgnoreProperties(ignoreUnknown = true)
  public static class Payload {
    /** 이번 등록 요청을 식별하는 고유 ID — 웹훅 매칭 키. */
    private String requestId;

    /** 저장된 이체 요청 건수. */
    private Integer count;
  }
}
