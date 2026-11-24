package com.easyrent.backend.domain.v1.admin.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.admin.repository.AdminLogRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.logging.SecurityAuditLogger;
import com.easyrent.backend.global.security.AdminPrincipal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

@Tag("unit")
class AdminLogPiiAccessTest {

  private final AdminLogRepository repository = mock(AdminLogRepository.class);
  private final AdminLogService service =
      new AdminLogService(repository, mock(SecurityAuditLogger.class));

  @AfterEach
  void clear() {
    SecurityContextHolder.clearContext();
  }

  private void loginAsAdmin() {
    AdminPrincipal admin = new AdminPrincipal(7L, "op", "OPERATOR", Instant.now(), Instant.now());
    SecurityContextHolder.getContext()
        .setAuthentication(
            new UsernamePasswordAuthenticationToken(admin, null, admin.getAuthorities()));
  }

  private void access() {
    service.logPiiAccess("MEMBER_DETAIL", "M0001", List.of("phone"), "op", "1.2.3.4", "ua");
  }

  @Test
  @DisplayName("열람 기록이 저장되면 통과")
  void recorded() {
    loginAsAdmin();
    assertThatCode(this::access).doesNotThrowAnyException();
    verify(repository).save(any());
  }

  @Test
  @DisplayName("열람자를 알 수 없거나 기록 저장이 실패하면 예외 — 호출부가 민감정보를 응답하지 못한다")
  void blockedWhenNotRecorded() {
    assertThatThrownBy(this::access)
        .isInstanceOf(CustomException.class)
        .hasFieldOrPropertyWithValue("errorCode", ErrorCode.AUDIT_LOG_FAILED);

    loginAsAdmin();
    when(repository.save(any())).thenThrow(new RuntimeException("db down"));
    assertThatThrownBy(this::access)
        .isInstanceOf(CustomException.class)
        .hasFieldOrPropertyWithValue("errorCode", ErrorCode.AUDIT_LOG_FAILED);
  }
}
