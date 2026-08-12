package com.easyrent.backend.domain.v1.auth.dto.response;

import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class LogoutResponse {

  private String message;

  @Builder
  public LogoutResponse(String message) {
    this.message = message;
  }
}
