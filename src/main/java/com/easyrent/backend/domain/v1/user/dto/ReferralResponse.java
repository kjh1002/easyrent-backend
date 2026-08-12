package com.easyrent.backend.domain.v1.user.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class ReferralResponse {

  private String referralCode;
  private String referralLink;
  private Integer referredCount;
  private Integer earnedPoints;

  @Builder
  public ReferralResponse(
      String referralCode, String referralLink, Integer referredCount, Integer earnedPoints) {
    this.referralCode = referralCode;
    this.referralLink = referralLink;
    this.referredCount = referredCount;
    this.earnedPoints = earnedPoints;
  }
}
