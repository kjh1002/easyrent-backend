package com.easyrent.backend.domain.v1.auth.dto.request;

// TODO: 소셜로그인 -  구현 예정. OAuth 콜백 시 사용
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class SocialCallbackRequest {

  @NotBlank(message = "provider는 필수입니다.")
  @Pattern(regexp = "^(KAKAO|NAVER)$", message = "KAKAO 또는 NAVER만 지원합니다.")
  private String provider;

  @NotBlank(message = "providerId는 필수입니다.")
  private String providerId;

  private String email;
  private String name;
  private String phone;
  private String birth;

  @Builder
  public SocialCallbackRequest(
      String provider, String providerId, String email, String name, String phone, String birth) {
    this.provider = provider;
    this.providerId = providerId;
    this.email = email;
    this.name = name;
    this.phone = phone;
    this.birth = birth;
  }
}
