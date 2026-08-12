package com.easyrent.backend.domain.v1.coupon.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class CouponValidateRequest {

  @NotBlank(message = "쿠폰 코드는 필수입니다.")
  private String couponCode;

  @NotNull(message = "금액은 필수입니다.")
  @DecimalMin(value = "0", message = "금액은 0 이상이어야 합니다.")
  private BigDecimal amount;

  @Builder
  public CouponValidateRequest(String couponCode, BigDecimal amount) {
    this.couponCode = couponCode;
    this.amount = amount;
  }
}
