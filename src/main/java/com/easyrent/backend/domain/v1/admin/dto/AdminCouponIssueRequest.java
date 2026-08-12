package com.easyrent.backend.domain.v1.admin.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class AdminCouponIssueRequest {

  @NotEmpty(message = "사용자 ID 목록은 필수입니다.")
  private List<Long> userIds;

  @Builder
  public AdminCouponIssueRequest(List<Long> userIds) {
    this.userIds = userIds;
  }
}
