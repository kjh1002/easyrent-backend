package com.easyrent.backend.domain.v1.auth.dto.response;

import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class AuthResponse {

  private String accessToken;
  private String refreshToken;
  private AuthUserResponse user;

  /** 추천인 등록 실패 사유 (signup 응답에서만 사용). null이면 정상 적용되었거나 코드 미입력. 값이 있으면 프론트에서 토스트 등으로 안내. */
  private String referralWarning;

  /** 휴면 상태였다가 이번 로그인으로 자동 해제되었는지. true면 프론트에서 "휴면이 해제됐어요" 안내. */
  private Boolean dormancyRestored;

  @Builder
  public AuthResponse(
      String accessToken,
      String refreshToken,
      AuthUserResponse user,
      String referralWarning,
      Boolean dormancyRestored) {
    this.accessToken = accessToken;
    this.refreshToken = refreshToken;
    this.user = user;
    this.referralWarning = referralWarning;
    this.dormancyRestored = dormancyRestored;
  }
}
