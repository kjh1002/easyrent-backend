package com.easyrent.backend.domain.v1.payment.dto.response;

import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class PaymentFailCallbackResponse {

  private String status;
  private String message;
  private String failReason;

  @Builder
  public PaymentFailCallbackResponse(String status, String message, String failReason) {
    this.status = status;
    this.message = message;
    this.failReason = failReason;
  }
}
