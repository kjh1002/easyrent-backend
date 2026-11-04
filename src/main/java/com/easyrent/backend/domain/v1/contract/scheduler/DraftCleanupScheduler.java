package com.easyrent.backend.domain.v1.contract.scheduler;

import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.contract.repository.ContractDraftRepository;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.global.scheduling.ClusterJobLock;
import java.time.Duration;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Draft 자동 정리 스케줄러. 매일 오전 10시에 두 가지 정리를 수행한다.
 *
 * <ol>
 *   <li>{@code ContractDraft} (multi-step 폼 임시저장 별도 테이블): updatedAt 이 24시간 이상 지난 건 hard delete
 *   <li>{@code Contract} status=DRAFT (분석 대기 중인 신규 계약): updatedAt 이 24시간 이상 지난 건 soft delete
 *       (deleted=true). 기존 cancel 흐름과 동일한 보존 정책을 따른다.
 * </ol>
 *
 * <p>임계값은 24시간으로 고정. 사용자가 폼을 저장하거나 분석 워커가 성공/실패로 상태를 갱신하면 updatedAt 이 refresh 되어 정리 대상에서 제외된다.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class DraftCleanupScheduler {

  private final ClusterJobLock clusterJobLock;

  private static final Duration STALE_THRESHOLD = Duration.ofDays(1);

  private final ContractDraftRepository contractDraftRepository;
  private final ContractRepository contractRepository;

  @Scheduled(cron = "0 0 10 * * *")
  @Transactional
  public void cleanupStaleDrafts() {
    if (!clusterJobLock.acquire("draft-cleanup")) {
      return;
    }
    LocalDateTime cutoff = LocalDateTime.now().minus(STALE_THRESHOLD);
    int draftRows = contractDraftRepository.deleteByUpdatedAtBefore(cutoff);
    int contractRows = contractRepository.softDeleteStaleByStatus(ContractStatus.DRAFT, cutoff);
    log.info("Draft 정리 완료 ContractDraft={}건 Contract(DRAFT)={}건", draftRows, contractRows);
  }
}
