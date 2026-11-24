package com.easyrent.backend.domain.v1.payment.dto.pg;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 다날 결제 승인(confirm) API 응답 */
@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class DanalConfirmResponse {

  private static final String SUCCESS_CODE = "SUCCESS";

  private String code;
  private String message;
  private String transactionId;
  private String orderId;
  private String cardName;
  private String cardNo;
  private String approveNo;
  private String installmentMonths;

  public boolean isSuccess() {
    return SUCCESS_CODE.equalsIgnoreCase(code);
  }
}
