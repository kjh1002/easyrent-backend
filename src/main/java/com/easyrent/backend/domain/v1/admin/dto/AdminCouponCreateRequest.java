package com.easyrent.backend.domain.v1.admin.dto;

import com.easyrent.backend.domain.v1.coupon.entity.Coupon.DiscountType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class AdminCouponCreateRequest {

  @NotBlank(message = "쿠폰 코드는 필수입니다.")
  private String couponCode;

  @NotBlank(message = "쿠폰명은 필수입니다.")
  private String couponName;

  @NotNull(message = "할인 유형은 필수입니다.")
  private DiscountType discountType;

  private BigDecimal discountValue;
  private BigDecimal maxDiscountAmount;
  private BigDecimal minOrderAmount = BigDecimal.ZERO;
  private LocalDateTime validFrom;
  private LocalDateTime validUntil;
  private Integer usageLimit;
  private Boolean isActive = true;

  /** 혜택 카드 아이콘 (easyrent.example.com/ad/ 내 파일명, 예: heart-icon.svg) */
  private String iconName;

  @Builder
  public AdminCouponCreateRequest(
      String couponCode,
      String couponName,
      DiscountType discountType,
      BigDecimal discountValue,
      BigDecimal maxDiscountAmount,
      BigDecimal minOrderAmount,
      LocalDateTime validFrom,
      LocalDateTime validUntil,
      Integer usageLimit,
      Boolean isActive,
      String iconName) {
    this.couponCode = couponCode;
    this.couponName = couponName;
    this.discountType = discountType;
    this.discountValue = discountValue;
    this.maxDiscountAmount = maxDiscountAmount;
    this.minOrderAmount = minOrderAmount != null ? minOrderAmount : BigDecimal.ZERO;
    this.validFrom = validFrom;
    this.validUntil = validUntil;
    this.usageLimit = usageLimit;
    this.isActive = isActive != null ? isActive : true;
    this.iconName = iconName;
  }
}
