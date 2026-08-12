package com.easyrent.backend.domain.v1.admin.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class AdminRefundRejectRequest {

  private String adminMemo;

  @Builder
  public AdminRefundRejectRequest(String adminMemo) {
    this.adminMemo = adminMemo;
  }
}
