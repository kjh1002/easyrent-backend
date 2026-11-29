package com.easyrent.backend.domain.v1.user.scheduler;

import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.service.PrivacyPurgeService;
import com.easyrent.backend.global.scheduling.ClusterJobLock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 개인정보 파기 스케줄러 (PIPA). 매일 새벽 4시 30분 실행.
 *
 * <ol>
 *   <li>phone_hmac backfill — 원본 phone 이 아직 남아있는 과거 탈퇴 로그에 HMAC 을 채운다.
 *   <li>익명화 — 예전에 저장된 {@code withdrawal_logs} 의 원본 PII(phone/email/name)를 null 로 파기한다. 지금은 탈퇴할 때
 *       원본을 저장하지 않는다.
 * </ol>
 *
 * <p>순서가 중요하다. 익명화가 먼저 돌면 phone 이 사라져 HMAC 을 만들 수 없으므로, 반드시 backfill 을 먼저 끝낸 뒤 익명화한다.
 *
 * <p>탈퇴 회원 복구 기능은 없으므로 원본 PII 는 불필요하다. {@code phone_hmac} 과 {@code user_id} 는 유지하여 다른 소셜 우회 재가입 탐지와
 * 같은 소셜 재가입 판정이 계속 동작하게 한다. FK/이력 보존을 위해 row 삭제 대신 필드만 파기한다.
 *
 * <p>파기 건수만 로깅하고 원본 PII 는 절대 로깅하지 않는다.
 *
 * <p>운영 스위치: {@code privacy.purge.enabled=false} 로 끌 수 있고(기본 켜짐), {@code privacy.purge.cron} 으로 실행
 * 시각을 덮어쓸 수 있다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "privacy.purge.enabled", havingValue = "true", matchIfMissing = true)
public class PrivacyPurgeScheduler {

  private final ClusterJobLock clusterJobLock;

  /** 재가입 방지 정보(탈퇴 로그 phone_hmac, 혜택 지급 이력) 보관기간. */
  private static final int RETENTION_YEARS = 1;

  /** 계약·결제 기록 법정 보존 기간 — 개인정보 처리방침 고지(전자상거래법·전자금융거래법 5년)와 일치해야 한다. */
  private static final int TRANSACTION_RETENTION_YEARS = 5;

  /** backfill 청크 크기. */
  private static final int BACKFILL_CHUNK_SIZE = 200;

  /** 무한 루프 방지용 상한 (= 최대 200,000 건). */
  private static final int BACKFILL_MAX_CHUNKS = 1000;

  private final PrivacyPurgeService privacyPurgeService;

  @Scheduled(cron = "${privacy.purge.cron:0 30 4 * * *}")
  public void purgeDaily() {
    if (!clusterJobLock.acquire("privacy-purge")) {
      return;
    }
    log.info("[PrivacyPurgeScheduler] 시작");

    int backfilled = backfillPhoneHmac();
    if (backfilled < 0) {
      // backfill 미완 상태로 익명화하면 남은 행의 phone 이 HMAC 없이 파기되어
      // 재가입 탐지가 영구 손실된다 — 이번 회차는 익명화를 건너뛰고 다음 실행에서 이어간다.
      log.warn("[PrivacyPurgeScheduler] phone_hmac backfill 미완 — 익명화 건너뜀 (다음 실행에서 재시도)");
      return;
    }

    LocalDateTime cutoff = LocalDateTime.now().minusDays(User.SEPARATION_DAYS);
    int logsAnonymized = privacyPurgeService.anonymizeExpired(LocalDateTime.now());
    int retentionPurged =
        privacyPurgeService.purgeRetentionExpired(LocalDateTime.now().minusYears(RETENTION_YEARS));

    // 전자상거래법·전자금융거래법 보존 기간(5년)이 끝난 분리 보관 거래 정보 파기. 하루 500건 상한.
    int transactionsDestroyed =
        privacyPurgeService.destroyRetentionExpired(
            LocalDateTime.now().minusYears(TRANSACTION_RETENTION_YEARS), cutoff, 500);

    log.info(
        "[PrivacyPurgeScheduler] 완료 phone_hmac backfill={}건 withdrawal_logs PII 익명화={}건 1년 경과 파기={}건"
            + " 5년 경과 거래정보 파기={}건",
        backfilled,
        logsAnonymized,
        retentionPurged,
        transactionsDestroyed);
  }

  /** 기존 회원 users.phone_hmac 채우기 — 기동 시 1회 (UNIQUE 중복가입 방지가 과거 가입자에도 적용되도록). */
  @EventListener(ApplicationReadyEvent.class)
  public void backfillUserPhoneHmac() {
    long cursor = 0;
    for (int i = 0; i < BACKFILL_MAX_CHUNKS && cursor >= 0; i++) {
      cursor = privacyPurgeService.backfillUserPhoneHmacChunk(cursor, BACKFILL_CHUNK_SIZE);
    }
  }

  /**
   * phone 이 남아있는 행의 phone_hmac 을 청크 단위로 채운다.
   *
   * @return 처리 건수. 상한 도달로 미완이면 -1 (호출부는 익명화를 건너뛴다 — HMAC 유실 방지).
   */
  private int backfillPhoneHmac() {
    int total = 0;
    for (int i = 0; i < BACKFILL_MAX_CHUNKS; i++) {
      int processed = privacyPurgeService.backfillPhoneHmacChunk(BACKFILL_CHUNK_SIZE);
      total += processed;
      if (processed < BACKFILL_CHUNK_SIZE) {
        return total;
      }
    }
    log.warn("[PrivacyPurgeScheduler] phone_hmac backfill 상한 도달, 다음 실행에서 이어서 처리 total={}건", total);
    return -1;
  }
}
