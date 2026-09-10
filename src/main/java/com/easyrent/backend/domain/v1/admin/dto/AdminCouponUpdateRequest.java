package com.easyrent.backend.domain.v1.admin.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class AdminCouponUpdateRequest {

  private String couponName;
  private Boolean isActive;

  /** 혜택 카드 아이콘 (easyrent.example.com/ad/ 내 파일명, 예: heart-icon.svg) */
  private String iconName;

  @Builder
  public AdminCouponUpdateRequest(String couponName, Boolean isActive, String iconName) {
    this.couponName = couponName;
    this.isActive = isActive;
    this.iconName = iconName;
  }
}
