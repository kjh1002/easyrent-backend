package com.easyrent.backend.domain.v1.admin.dto;

import jakarta.validation.constraints.Size;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 관리자 송금 완료 처리 요청(선택 증빙 첨부).
 *
 * <p>두 필드 모두 선택 — null 이면 기존 동작(증빙 없이 송금완료 마킹)과 동일하다. 값이 있으면 이체확인증 URL/결제코드를 함께 저장한다.
 */
@Getter
@Setter
@NoArgsConstructor
public class AdminTransferCompleteRequest {

  /** 빅스페이먼츠 이체확인증 파일 URL (프론트가 receipt-upload-url 로 업로드 후 받은 fileUrl). */
  @Size(max = 2048, message = "이체확인증 URL 이 너무 깁니다.")
  private String transferReceiptUrl;

  /** 빅스페이먼츠 결제코드. */
  @Size(max = 100, message = "결제코드는 100자 이하여야 합니다.")
  private String bigsPaymentCode;

  @Builder
  public AdminTransferCompleteRequest(String transferReceiptUrl, String bigsPaymentCode) {
    this.transferReceiptUrl = transferReceiptUrl;
    this.bigsPaymentCode = bigsPaymentCode;
  }
}
