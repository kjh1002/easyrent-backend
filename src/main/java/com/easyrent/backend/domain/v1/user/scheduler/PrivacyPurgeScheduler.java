package com.easyrent.backend.domain.v1.user.scheduler;

import com.easyrent.backend.domain.v1.user.repository.WithdrawalLogRepository;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 개인정보 파기 스케줄러 (PIPA). 매일 새벽 4시 30분 실행.
 *
 * <p>복구창(30일) 지난 {@code withdrawal_logs} 의 원본 PII(phone/email/name)를 null 익명화한다. 복구는 30일 내만 가능하므로 그
 * 이후 원본은 불필요하다. {@code phone_hmac} 과 {@code user_id} 는 유지하여 다른 소셜 재가입 탐지(Tier1b)와 같은 소셜 재가입
 * 판정(Tier2)이 계속 동작하게 한다. FK/이력 보존을 위해 row 삭제 대신 필드만 파기한다.
 *
 * <p>파기 건수만 로깅하고 원본 PII 는 절대 로깅하지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PrivacyPurgeScheduler {

  /** WithdrawalService.RECOVERY_DAYS 와 동일하게 유지. */
  private static final int RECOVERY_DAYS = 30;

  private final WithdrawalLogRepository withdrawalLogRepository;

  @Scheduled(cron = "0 30 4 * * *")
  @Transactional
  public void purgeDaily() {
    log.info("[PrivacyPurgeScheduler] 시작");
    LocalDateTime cutoff = LocalDateTime.now().minusDays(RECOVERY_DAYS);
    int logsAnonymized = withdrawalLogRepository.anonymizeExpired(cutoff);
    log.info("[PrivacyPurgeScheduler] 완료 withdrawal_logs PII 익명화={}건", logsAnonymized);
  }
}
