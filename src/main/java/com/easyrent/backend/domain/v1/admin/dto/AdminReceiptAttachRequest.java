package com.easyrent.backend.domain.v1.admin.dto;

import jakarta.validation.constraints.Size;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 이미 송금완료된 결제에 이체확인증/결제코드를 나중에 첨부(또는 교체)하는 요청.
 *
 * <p>두 필드 모두 선택이나 서비스에서 최소 하나는 있어야 유효(둘 다 비면 INVALID_INPUT). 저장 시 receiptUploadedAt 을 갱신한다.
 */
@Getter
@Setter
@NoArgsConstructor
public class AdminReceiptAttachRequest {

  /** 빅스페이먼츠 이체확인증 파일 URL. */
  @Size(max = 2048, message = "이체확인증 URL 이 너무 깁니다.")
  private String transferReceiptUrl;

  /** 빅스페이먼츠 결제코드. */
  @Size(max = 100, message = "결제코드는 100자 이하여야 합니다.")
  private String bigsPaymentCode;

  @Builder
  public AdminReceiptAttachRequest(String transferReceiptUrl, String bigsPaymentCode) {
    this.transferReceiptUrl = transferReceiptUrl;
    this.bigsPaymentCode = bigsPaymentCode;
  }
}
