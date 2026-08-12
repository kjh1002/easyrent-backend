package com.easyrent.backend.domain.v1.payment.dto.response;

import java.math.BigDecimal;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class PaymentPrepareResponse {

  private String orderId;
  private String orderName;
  private Long contractId;
  private BigDecimal baseAmount;
  private BigDecimal couponDiscount;
  private BigDecimal pointDiscount;
  private BigDecimal fee;
  private BigDecimal preSettlementFee;
  private BigDecimal finalAmount;
  private String merchantId;
  private String userId;

  @Builder
  public PaymentPrepareResponse(
      String orderId,
      String orderName,
      Long contractId,
      BigDecimal baseAmount,
      BigDecimal couponDiscount,
      BigDecimal pointDiscount,
      BigDecimal fee,
      BigDecimal preSettlementFee,
      BigDecimal finalAmount,
      String merchantId,
      String userId) {
    this.orderId = orderId;
    this.orderName = orderName;
    this.contractId = contractId;
    this.baseAmount = baseAmount;
    this.couponDiscount = couponDiscount;
    this.pointDiscount = pointDiscount;
    this.fee = fee;
    this.preSettlementFee = preSettlementFee;
    this.finalAmount = finalAmount;
    this.merchantId = merchantId;
    this.userId = userId;
  }
}
