package com.zette.backend.domain.v1.auth.dto.response;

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

  @Builder
  public RefreshResponse(String accessToken, Long expiresIn) {
    this.accessToken = accessToken;
    this.expiresIn = expiresIn;
  }
}
