package com.easyrent.backend.domain.v1.auth.dto.response;

// TODO: 소셜로그인 -  구현 예정. OAuth 콜백 응답용
import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class SocialCallbackResponse {

  private String email;
  private String name;
  private String phone;
  private String birth;
  private String provider;
  private String providerId;

  @Builder
  public SocialCallbackResponse(
      String email, String name, String phone, String birth, String provider, String providerId) {
    this.email = email;
    this.name = name;
    this.phone = phone;
    this.birth = birth;
    this.provider = provider;
    this.providerId = providerId;
  }
}
