package com.easyrent.backend.domain.v1.payment.dto.response;

import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class PaymentSuccessCallbackResponse {

  private String status;
  private Long paymentId;
  private String message;
  private String redirect;

  @Builder
  public PaymentSuccessCallbackResponse(
      String status, Long paymentId, String message, String redirect) {
    this.status = status;
    this.paymentId = paymentId;
    this.message = message;
    this.redirect = redirect;
  }
}
