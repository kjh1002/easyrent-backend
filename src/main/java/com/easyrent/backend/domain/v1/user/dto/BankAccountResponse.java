package com.easyrent.backend.domain.v1.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 계좌 조회 응답.
 *
 * <p>GET /api/v1/users/me/bank-accounts
 *
 * <p>프론트 연동: DB에는 암호화된 계좌번호가 저장되며, 응답에는 전체 번호와 마스킹된 번호가 함께 내려갑니다.
 */
@Getter
@Setter
@NoArgsConstructor
@Schema(description = "계좌 조회 응답")
public class BankAccountResponse {

  @Schema(description = "계좌 ID (삭제 시 path variable로 사용)")
  private Long id;

  @Schema(description = "은행코드", example = "088")
  private String bankCode;

  @Schema(description = "은행명", example = "신한은행")
  private String bankName;

  @Schema(description = "전체 계좌번호 (복호화된 값)", example = "1101234567890")
  private String accountNumber;

  @Schema(description = "마스킹된 계좌번호 (뒤 2자리만 노출)", example = "****-****-**34")
  private String accountNumberMasked;

  @Schema(description = "예금주명", example = "홍길동")
  private String accountHolder;

  @Schema(description = "기본 계좌 여부")
  private Boolean isDefault;

  @Builder
  public BankAccountResponse(
      Long id,
      String bankCode,
      String bankName,
      String accountNumber,
      String accountNumberMasked,
      String accountHolder,
      Boolean isDefault) {
    this.id = id;
    this.bankCode = bankCode;
    this.bankName = bankName;
    this.accountNumber = accountNumber;
    this.accountNumberMasked = accountNumberMasked;
    this.accountHolder = accountHolder;
    this.isDefault = isDefault;
  }
}
