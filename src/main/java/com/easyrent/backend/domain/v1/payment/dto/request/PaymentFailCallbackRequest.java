package com.easyrent.backend.domain.v1.payment.dto.request;

import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class PaymentFailCallbackRequest {

  private String code;
  private String message;
  private String orderId;

  @Builder
  public PaymentFailCallbackRequest(String code, String message, String orderId) {
    this.code = code;
    this.message = message;
    this.orderId = orderId;
  }
}
