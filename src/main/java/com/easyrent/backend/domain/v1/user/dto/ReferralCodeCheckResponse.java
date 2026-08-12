package com.easyrent.backend.domain.v1.user.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class ReferralCodeCheckResponse {

  /** 코드 자체의 유효성: 존재 + 활성 owner. */
  private boolean valid;

  /** 현재 사용자에게 적용 가능한지. false 면 코드 자체는 valid 라도 가입 시 추천인 등록은 거부됨. */
  private Boolean applicableForCurrentUser;

  /** applicableForCurrentUser=false 일 때 노출 가능한 사유 문구. */
  private String reason;
}
