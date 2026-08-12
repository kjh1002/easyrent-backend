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
public class SmsVerifyRequest {

  @NotBlank(message = "전화번호는 필수입니다.")
  @Pattern(regexp = "^01[0-9]{8,9}$", message = "올바른 전화번호 형식이 아닙니다.")
  private String phone;

  @NotBlank(message = "인증번호는 필수입니다.")
  @Pattern(regexp = "^[0-9]{6}$", message = "인증번호는 6자리 숫자여야 합니다.")
  private String code;

  @Builder
  public SmsVerifyRequest(String phone, String code) {
    this.phone = phone;
    this.code = code;
  }
}
