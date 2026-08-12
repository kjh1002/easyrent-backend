package com.easyrent.backend.domain.v1.admin.dto;

import jakarta.validation.constraints.Size;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 관리자 수동 검수 — 승인 요청. 코멘트는 선택. */
@Getter
@Setter
@NoArgsConstructor
public class AdminContractReviewApproveRequest {

  @Size(max = 500, message = "코멘트는 500자 이하여야 합니다.")
  private String comment;

  @Builder
  public AdminContractReviewApproveRequest(String comment) {
    this.comment = comment;
  }
}
