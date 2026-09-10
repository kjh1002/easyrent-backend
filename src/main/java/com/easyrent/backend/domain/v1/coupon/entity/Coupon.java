package com.easyrent.backend.domain.v1.coupon.entity;

import com.easyrent.backend.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "coupons")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Coupon extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, unique = true, length = 50, name = "coupon_code")
  private String couponCode;

  @Column(nullable = false, length = 100, name = "coupon_name")
  private String couponName;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20, name = "discount_type")
  private DiscountType discountType;

  @Column(name = "discount_value", precision = 15, scale = 2)
  private BigDecimal discountValue;

  @Column(name = "max_discount_amount", precision = 15, scale = 0)
  private BigDecimal maxDiscountAmount;

  @Column(name = "min_order_amount", precision = 15, scale = 0)
  private BigDecimal minOrderAmount = BigDecimal.ZERO;

  @Column(name = "valid_from")
  private LocalDateTime validFrom;

  @Column(name = "valid_until")
  private LocalDateTime validUntil;

  @Column(name = "usage_limit")
  private Integer usageLimit;

  @Column(name = "used_count")
  private Integer usedCount = 0;

  @Column(nullable = false, name = "is_active")
  private Boolean isActive = true;

  /** 혜택 카드 표시용 아이콘 (easyrent.example.com/ad/ 내 파일명, 예: heart-icon.svg) */
  @Column(length = 100, name = "icon_name")
  private String iconName;

  @Builder
  public Coupon(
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

  public enum DiscountType {
    PERCENT,
    FIXED,
    FEE_FREE,
    FEE_DISCOUNT
  }
}
