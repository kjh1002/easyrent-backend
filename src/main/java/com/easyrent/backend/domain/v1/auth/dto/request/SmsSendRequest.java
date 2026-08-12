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
public class SmsSendRequest {

  @NotBlank(message = "전화번호는 필수입니다.")
  @Pattern(regexp = "^01[0-9]{8,9}$", message = "올바른 전화번호 형식이 아닙니다.")
  private String phone;

  /** 발송 용도. "SIGNUP" 이면 발송 전 중복 가입 번호를 사전 검사한다. (아이디찾기 등은 미지정) */
  private String purpose;

  @Builder
  public SmsSendRequest(String phone, String purpose) {
    this.phone = phone;
    this.purpose = purpose;
  }
}
