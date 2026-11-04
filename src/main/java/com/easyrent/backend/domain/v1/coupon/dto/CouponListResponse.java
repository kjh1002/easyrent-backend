package com.easyrent.backend.domain.v1.coupon.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class CouponListResponse {

  private Long id;

  @JsonProperty("couponId")
  private Long couponId;

  @JsonProperty("couponCode")
  private String couponCode;

  @JsonProperty("couponName")
  private String couponName;

  @JsonProperty("discountType")
  private String discountType;

  @JsonProperty("discountValue")
  private BigDecimal discountValue;

  @JsonProperty("minOrderAmount")
  private BigDecimal minOrderAmount;

  private String status;

  @JsonProperty("issued_at")
  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime issuedAt;

  @JsonProperty("validUntil")
  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime validUntil;

  /** 혜택 카드 아이콘 URL (iconName 있을 때만) */
  @JsonProperty("iconUrl")
  private String iconUrl;

  @Builder
  public CouponListResponse(
      Long id,
      Long couponId,
      String couponCode,
      String couponName,
      String discountType,
      BigDecimal discountValue,
      BigDecimal minOrderAmount,
      String status,
      LocalDateTime issuedAt,
      LocalDateTime validUntil,
      String iconUrl) {
    this.id = id;
    this.couponId = couponId;
    this.couponCode = couponCode;
    this.couponName = couponName;
    this.discountType = discountType;
    this.discountValue = discountValue;
    this.minOrderAmount = minOrderAmount;
    this.status = status;
    this.issuedAt = issuedAt;
    this.validUntil = validUntil;
    this.iconUrl = iconUrl;
  }
}
