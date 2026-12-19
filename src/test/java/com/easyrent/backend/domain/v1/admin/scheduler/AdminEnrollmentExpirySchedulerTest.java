package com.easyrent.backend.domain.v1.admin.scheduler;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.admin.entity.AdminAccount;
import com.easyrent.backend.domain.v1.admin.entity.AdminRole;
import com.easyrent.backend.domain.v1.admin.repository.AdminAccountRepository;
import com.easyrent.backend.global.logging.SecurityAuditLogger;
import com.easyrent.backend.global.scheduling.ClusterJobLock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

@Tag("unit")
class AdminEnrollmentExpirySchedulerTest {

  private final ClusterJobLock lock = mock(ClusterJobLock.class);
  private final AdminAccountRepository repository = mock(AdminAccountRepository.class);
  private final AdminEnrollmentExpiryScheduler scheduler =
      new AdminEnrollmentExpiryScheduler(lock, repository, mock(SecurityAuditLogger.class));

  @Test
  @DisplayName("발급 후 12시간이 지나도록 2차 인증을 등록하지 않은 계정만 조회해 삭제한다")
  void deletesAccountsPastDeadline() {
    AdminAccount stale =
        AdminAccount.builder().username("new").password("hash").role(AdminRole.OPERATOR).build();
    when(lock.acquire("admin-enrollment-expiry")).thenReturn(true);
    when(repository.findByTotpEnabledFalseAndLastLoginAtIsNullAndCreatedAtBefore(any()))
        .thenReturn(List.of(stale));

    scheduler.deleteUnenrolledAccounts();

    ArgumentCaptor<LocalDateTime> cutoff = ArgumentCaptor.forClass(LocalDateTime.class);
    verify(repository)
        .findByTotpEnabledFalseAndLastLoginAtIsNullAndCreatedAtBefore(cutoff.capture());
    assertThat(Duration.between(cutoff.getValue(), LocalDateTime.now()))
        .isBetween(Duration.ofHours(12), Duration.ofHours(12).plusMinutes(1));
    verify(repository).delete(stale);
  }

  @Test
  @DisplayName("다른 노드가 이미 실행했으면 아무것도 지우지 않는다")
  void skipsWhenLockNotAcquired() {
    when(lock.acquire("admin-enrollment-expiry")).thenReturn(false);
    scheduler.deleteUnenrolledAccounts();
    verify(repository, never()).delete(any(AdminAccount.class));
  }
}
