package com.easyrent.backend.domain.v1.coupon.dto;

import java.util.List;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class CouponPageResponse {

  private List<CouponListResponse> coupons;
  private int totalCount;

  @Builder
  public CouponPageResponse(List<CouponListResponse> coupons, int totalCount) {
    this.coupons = coupons;
    this.totalCount = totalCount;
  }
}
