package com.easyrent.backend.domain.v1.auth.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 회원가입 시 약관 동의 항목 (code 기준) */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class TermsAgreementItemRequest {

  @NotBlank(message = "약관 code는 필수입니다.")
  private String code;

  @NotNull(message = "동의 여부는 필수입니다.")
  private Boolean agreed;
}
