package com.easyrent.backend.domain.v1.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 관리자 수동 검수 — 반려 요청. 반려 사유는 필수, 사용자에게 그대로 노출됨. */
@Getter
@Setter
@NoArgsConstructor
public class AdminContractReviewRejectRequest {

  @NotBlank(message = "반려 사유는 필수입니다.")
  @Size(max = 500, message = "사유는 500자 이하여야 합니다.")
  private String reason;

  @Builder
  public AdminContractReviewRejectRequest(String reason) {
    this.reason = reason;
  }
}
