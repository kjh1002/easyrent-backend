package com.easyrent.backend.domain.v1.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 계좌 수정 요청.
 *
 * <p>PATCH /api/v1/users/me/bank-accounts/{id}
 *
 * <p>필드는 선택적으로 전달 가능하며, null 인 값은 수정하지 않습니다.
 */
@Getter
@Setter
@NoArgsConstructor
@Schema(description = "계좌 수정 요청")
public class BankAccountUpdateRequest {

  @Schema(description = "은행코드 (예: 004=국민, 088=신한)", example = "088", maxLength = 10)
  @Size(max = 10)
  private String bankCode;

  @Schema(description = "은행명 (표시용)", example = "신한은행", maxLength = 50)
  @Size(max = 50)
  private String bankName;

  @Schema(
      description = "새 계좌번호 (숫자만, 하이픈 없이). null 이면 변경 없음",
      example = "1101234567890",
      maxLength = 20)
  @Size(max = 20)
  private String accountNumber;

  @Schema(description = "예금주명. null 이면 변경 없음", example = "홍길동", maxLength = 50)
  @Size(max = 50)
  private String accountHolder;

  @Schema(description = "기본 계좌 여부. null 이면 변경 없음. true 이면 다른 계좌의 isDefault 해제", example = "true")
  private Boolean isDefault;

  @Builder
  public BankAccountUpdateRequest(
      String bankCode,
      String bankName,
      String accountNumber,
      String accountHolder,
      Boolean isDefault) {
    this.bankCode = bankCode;
    this.bankName = bankName;
    this.accountNumber = accountNumber;
    this.accountHolder = accountHolder;
    this.isDefault = isDefault;
  }
}
