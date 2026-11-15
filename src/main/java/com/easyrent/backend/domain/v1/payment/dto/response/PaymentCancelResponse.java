package com.easyrent.backend.domain.v1.payment.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class PaymentCancelResponse {

  private Long paymentId;
  private Long refundId;
  private BigDecimal refundAmount;
  private LocalDateTime cancelledAt;
  private String message;

  /** true 면 PG 취소가 보류되어 '취소 요청 접수' 상태 — 결제는 아직 취소되지 않았다. */
  private boolean pending;
}
