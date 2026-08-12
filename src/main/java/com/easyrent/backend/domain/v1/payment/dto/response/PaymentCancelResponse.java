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
}
