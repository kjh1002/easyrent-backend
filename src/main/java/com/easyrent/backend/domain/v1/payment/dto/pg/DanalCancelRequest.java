package com.easyrent.backend.domain.v1.payment.dto.pg;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import lombok.Builder;
import lombok.Getter;

/** 다날 결제 취소(cancel) API 요청 — https://developers.danalpay.com/reference/server/cancel */
@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class DanalCancelRequest {

  private final String method;
  private final String transactionId;
  private final BigDecimal amount;
  private final String merchantId;
  private final String cancelType; // C=전체, P=부분
  private final String cancelReason; // optional
}
