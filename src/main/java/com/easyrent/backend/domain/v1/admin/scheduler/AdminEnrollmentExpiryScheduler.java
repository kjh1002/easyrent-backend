package com.easyrent.backend.domain.v1.admin.scheduler;

import com.easyrent.backend.domain.v1.admin.entity.AdminAccount;
import com.easyrent.backend.domain.v1.admin.repository.AdminAccountRepository;
import com.easyrent.backend.global.logging.SecurityAuditLogger;
import com.easyrent.backend.global.scheduling.ClusterJobLock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
@Slf4j
public class AdminEnrollmentExpiryScheduler {

  static final Duration ENROLLMENT_DEADLINE = Duration.ofHours(12);

  private final ClusterJobLock clusterJobLock;
  private final AdminAccountRepository repository;
  private final SecurityAuditLogger securityAuditLogger;

  @Scheduled(cron = "0 */15 * * * *")
  @Transactional
  public void deleteUnenrolledAccounts() {
    if (!clusterJobLock.acquire("admin-enrollment-expiry")) {
      return;
    }
    List<AdminAccount> expired =
        repository.findByTotpEnabledFalseAndLastLoginAtIsNullAndCreatedAtBefore(
            LocalDateTime.now().minus(ENROLLMENT_DEADLINE));
    for (AdminAccount account : expired) {
      repository.delete(account);
      securityAuditLogger.event(
          "admin_account_expired",
          account.getUsername(),
          "ADMIN_ACCOUNT",
          account.getId(),
          SecurityAuditLogger.RESULT_SUCCESS);
      log.info(
          "2차 인증 미등록 관리자 계정 삭제 id={} username={} createdAt={}",
          account.getId(),
          account.getUsername(),
          account.getCreatedAt());
    }
  }
}
