package com.easyrent.backend.domain.v1.auth.dto.response;

import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class SmsSendResponse {

  private String message;
  private Integer expiresIn;

  @Builder
  public SmsSendResponse(String message, Integer expiresIn) {
    this.message = message;
    this.expiresIn = expiresIn;
  }
}
