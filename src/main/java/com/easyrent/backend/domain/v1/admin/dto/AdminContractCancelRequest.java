package com.easyrent.backend.domain.v1.admin.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class AdminContractCancelRequest {

  @NotBlank(message = "해지 사유는 필수입니다.")
  private String reason;

  @Builder
  public AdminContractCancelRequest(String reason) {
    this.reason = reason;
  }
}
