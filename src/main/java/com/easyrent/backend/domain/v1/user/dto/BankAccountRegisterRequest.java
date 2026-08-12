package com.easyrent.backend.domain.v1.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 계좌 등록 요청.
 *
 * <p>POST /api/v1/users/me/bank-accounts
 *
 * <p>프론트 연동: 환불용/정기이체용 계좌 등록 시 사용. 계좌번호는 서버에서 AES 암호화 후 DB 저장.
 */
@Getter
@Setter
@NoArgsConstructor
@Schema(description = "계좌 등록 요청")
public class BankAccountRegisterRequest {

  @Schema(
      description = "은행코드 (예: 004=국민, 088=신한)",
      example = "088",
      requiredMode = Schema.RequiredMode.REQUIRED,
      maxLength = 10)
  @NotBlank(message = "은행코드는 필수입니다.")
  @Size(max = 10)
  private String bankCode;

  @Schema(description = "은행명 (표시용)", example = "신한은행", maxLength = 50)
  @Size(max = 50)
  private String bankName;

  @Schema(
      description = "계좌번호 (숫자만, 하이픈 없이)",
      example = "1101234567890",
      requiredMode = Schema.RequiredMode.REQUIRED,
      maxLength = 20)
  @NotBlank(message = "계좌번호는 필수입니다.")
  @Size(max = 20)
  private String accountNumber;

  @Schema(
      description = "예금주명",
      example = "홍길동",
      requiredMode = Schema.RequiredMode.REQUIRED,
      maxLength = 50)
  @NotBlank(message = "예금주명은 필수입니다.")
  @Size(max = 50)
  private String accountHolder;

  @Schema(description = "기본 계좌 여부 (true 시 다른 계좌의 isDefault 해제)", example = "false")
  private Boolean isDefault = false;

  @Builder
  public BankAccountRegisterRequest(
      String bankCode,
      String bankName,
      String accountNumber,
      String accountHolder,
      Boolean isDefault) {
    this.bankCode = bankCode;
    this.bankName = bankName;
    this.accountNumber = accountNumber;
    this.accountHolder = accountHolder;
    this.isDefault = isDefault != null ? isDefault : false;
  }
}
