package com.easyrent.backend.domain.v1.payment.dto.request;

import java.math.BigDecimal;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class PaymentSuccessCallbackRequest {

  private String code;
  private String message;
  private String transactionId;
  private String orderId;
  private String method;
  private BigDecimal amount;

  @Builder
  public PaymentSuccessCallbackRequest(
      String code,
      String message,
      String transactionId,
      String orderId,
      String method,
      BigDecimal amount) {
    this.code = code;
    this.message = message;
    this.transactionId = transactionId;
    this.orderId = orderId;
    this.method = method;
    this.amount = amount;
  }
}
