package com.easyrent.backend.domain.v1.auth.dto.request;

import jakarta.validation.constraints.NotBlank;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class RefreshRequest {

  @NotBlank(message = "refreshToken은 필수입니다.")
  private String refreshToken;

  @Builder
  public RefreshRequest(String refreshToken) {
    this.refreshToken = refreshToken;
  }
}
