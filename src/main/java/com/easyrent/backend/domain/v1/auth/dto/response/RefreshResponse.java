package com.easyrent.backend.domain.v1.auth.dto.response;

import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class RefreshResponse {

  private String accessToken;
  private Long expiresIn;

  /** 회전(rotation)으로 새로 발급된 refresh token 원문. 헤더 모드 클라이언트가 저장을 갱신하는 데 사용. */
  private String refreshToken;

  @Builder
  public RefreshResponse(String accessToken, Long expiresIn, String refreshToken) {
    this.accessToken = accessToken;
    this.expiresIn = expiresIn;
    this.refreshToken = refreshToken;
  }
}
