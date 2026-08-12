package com.easyrent.backend.domain.v1.admin.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class AdminForceWithdrawRequest {

  @NotBlank(message = "탈퇴 사유는 필수입니다.")
  private String reason;

  @Builder
  public AdminForceWithdrawRequest(String reason) {
    this.reason = reason;
  }
}
