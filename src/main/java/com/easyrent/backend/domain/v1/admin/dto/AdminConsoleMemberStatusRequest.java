package com.easyrent.backend.domain.v1.admin.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 어드민 SPA(figma.site) 회원 상태 변경 요청.
 *
 * <p>status: "active" | "suspended" | "withdrawn" — 관리자가 설정 가능한 값. suspended 는 관리자 직권 정지 (도메인
 * SUSPENDED, 로그인 차단), withdrawn 은 강제 탈퇴로 매핑. 휴면(DORMANT)은 시스템이 자동으로만 전환하므로 여기서 설정 대상이 아니다.
 */
@Getter
@Setter
@NoArgsConstructor
public class AdminConsoleMemberStatusRequest {

  @NotBlank(message = "변경할 상태는 필수입니다.")
  private String status;

  @Builder
  public AdminConsoleMemberStatusRequest(String status) {
    this.status = status;
  }
}
