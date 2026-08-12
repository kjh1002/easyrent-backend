package com.easyrent.backend.domain.v1.auth.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class LoginRequest {

  @NotBlank(message = "provider는 필수입니다.")
  @Pattern(regexp = "^(KAKAO|NAVER)$", message = "KAKAO 또는 NAVER만 지원합니다.")
  private String provider;

  @NotBlank(message = "providerId는 필수입니다.")
  private String providerId;

  @Builder
  public LoginRequest(String provider, String providerId) {
    this.provider = provider;
    this.providerId = providerId;
  }
}
