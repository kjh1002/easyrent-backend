package com.easyrent.backend.domain.v1.coupon.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class CouponValidateResponse {

  @JsonProperty("isValid")
  private Boolean isValid;

  @JsonProperty("couponId")
  private Long couponId;

  @JsonProperty("couponName")
  private String couponName;

  @JsonProperty("discountType")
  private String discountType;

  @JsonProperty("discountValue")
  private BigDecimal discountValue;

  @JsonProperty("discountAmount")
  private BigDecimal discountAmount;

  @JsonProperty("finalAmount")
  private BigDecimal finalAmount;

  @Builder
  public CouponValidateResponse(
      Boolean isValid,
      Long couponId,
      String couponName,
      String discountType,
      BigDecimal discountValue,
      BigDecimal discountAmount,
      BigDecimal finalAmount) {
    this.isValid = isValid;
    this.couponId = couponId;
    this.couponName = couponName;
    this.discountType = discountType;
    this.discountValue = discountValue;
    this.discountAmount = discountAmount;
    this.finalAmount = finalAmount;
  }
}
