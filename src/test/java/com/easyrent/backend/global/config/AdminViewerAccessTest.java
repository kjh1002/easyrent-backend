package com.easyrent.backend.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class AdminViewerAccessTest {

  @Test
  @DisplayName("단지 중간관리자는 회원·거래 조회와 본인 계정 API 만 — 이체·계약서 검수·취소·개인정보 전체 열람은 거부")
  void viewerWhitelist() {
    assertThat(SecurityConfig.viewerAllowed("GET", "/api/v1/admin/console/bootstrap")).isTrue();
    assertThat(SecurityConfig.viewerAllowed("GET", "/api/v1/admin/auth/me")).isTrue();
    assertThat(SecurityConfig.viewerAllowed("POST", "/api/v1/admin/auth/extend")).isTrue();

    assertThat(SecurityConfig.viewerAllowed("POST", "/api/v1/admin/payments/1/transfer/register"))
        .isFalse();
    assertThat(SecurityConfig.viewerAllowed("PATCH", "/api/v1/admin/payments/1/transfer-complete"))
        .isFalse();
    assertThat(SecurityConfig.viewerAllowed("POST", "/api/v1/admin/console/contracts/C1/approve"))
        .isFalse();
    assertThat(SecurityConfig.viewerAllowed("GET", "/api/v1/admin/console/contracts/C1/file-url"))
        .isFalse();
    assertThat(SecurityConfig.viewerAllowed("POST", "/api/v1/admin/console/transactions/T1/cancel"))
        .isFalse();
    assertThat(SecurityConfig.viewerAllowed("GET", "/api/v1/admin/console/members/M1/pii"))
        .isFalse();
    assertThat(SecurityConfig.viewerAllowed("GET", "/api/v1/admin/console/export/members"))
        .isFalse();
    assertThat(SecurityConfig.viewerAllowed("PATCH", "/api/v1/admin/console/members/M1/status"))
        .isFalse();
    assertThat(SecurityConfig.viewerAllowed("POST", "/api/v1/admin/console/bootstrap")).isFalse();
    assertThat(SecurityConfig.viewerAllowed("GET", "/api/v1/admin/accounts")).isFalse();
  }
}
