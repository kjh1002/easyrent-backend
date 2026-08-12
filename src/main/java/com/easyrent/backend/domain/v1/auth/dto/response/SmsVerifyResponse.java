package com.easyrent.backend.domain.v1.auth.dto.response;

import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class SmsVerifyResponse {

  private Boolean verified;
  private String verifyToken;
  private Integer expiresIn;

  @Builder
  public SmsVerifyResponse(Boolean verified, String verifyToken, Integer expiresIn) {
    this.verified = verified;
    this.verifyToken = verifyToken;
    this.expiresIn = expiresIn;
  }
}
