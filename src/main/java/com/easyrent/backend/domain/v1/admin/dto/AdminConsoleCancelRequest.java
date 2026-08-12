package com.easyrent.backend.domain.v1.admin.dto;

import jakarta.validation.constraints.Size;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 어드민 SPA(figma.site) 결제 강제 취소 요청. 사유는 선택. */
@Getter
@Setter
@NoArgsConstructor
public class AdminConsoleCancelRequest {

  @Size(max = 500, message = "사유는 500자 이하여야 합니다.")
  private String reason;

  @Builder
  public AdminConsoleCancelRequest(String reason) {
    this.reason = reason;
  }
}
