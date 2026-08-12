package com.easyrent.backend.domain.v1.auth.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 소셜 로그인 후 회원가입 완료 요청 (JWT로 유저 식별, email 변경 가능) */
@Getter
@Setter
@NoArgsConstructor
public class SignupRequest {

  /** 이메일 (선택, 넘기면 기존 값에서 업데이트) */
  private String email;

  private String name;

  @NotBlank(message = "전화번호는 필수입니다.")
  @Pattern(regexp = "^01[0-9]{8,9}$", message = "올바른 전화번호 형식이 아닙니다.")
  private String phone;

  private String birth;

  @NotBlank(message = "verifyToken은 필수입니다.")
  private String verifyToken;

  private String referralCode;

  @NotNull(message = "약관 동의 목록은 필수입니다.")
  @Valid
  private List<TermsAgreementItemRequest> termsAgreements;

  @Builder
  public SignupRequest(
      String email,
      String name,
      String phone,
      String birth,
      String verifyToken,
      String referralCode,
      List<TermsAgreementItemRequest> termsAgreements) {
    this.email = email;
    this.name = name;
    this.phone = phone;
    this.birth = birth;
    this.verifyToken = verifyToken;
    this.referralCode = referralCode;
    this.termsAgreements = termsAgreements;
  }
}
