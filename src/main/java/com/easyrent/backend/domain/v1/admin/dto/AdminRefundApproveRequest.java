package com.easyrent.backend.domain.v1.admin.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class AdminRefundApproveRequest {

  private String adminMemo;

  @Builder
  public AdminRefundApproveRequest(String adminMemo) {
    this.adminMemo = adminMemo;
  }
}
