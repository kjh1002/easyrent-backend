package com.easyrent.backend.domain.v1.contract.scheduler;

import com.easyrent.backend.domain.v1.contract.service.ContractService;
import com.easyrent.backend.global.scheduling.ClusterJobLock;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 매일 자정 계약 사이클 전이를 순차 처리한다.
 *
 * <ol>
 *   <li>PAID + nextPaymentDate &lt; today → REGISTERED + 다음 사이클 nextPaymentDate. RECURRING/ONE_TIME
 *       모두 동일 적용.
 *   <li>REGISTERED/REVIEW_PENDING + nextPaymentDate &lt; today → nextPaymentDate 다음 사이클로 갱신. 상태 유지.
 *   <li>SCHEDULED + nextPaymentDate &lt;= today → TRANSFERRING. TRANSFERRING → PAID 는 {@code
 *       AdminPaymentService.completeTransfer} 가 담당.
 * </ol>
 *
 * <p>1단계로 어제 PAID 된 건이 REGISTERED 로 복귀하며 nextPaymentDate 가 미래로 갱신되므로 2단계 catch-up 의 대상이 되지 않는다.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class ContractCycleScheduler {

  private final ClusterJobLock clusterJobLock;

  private final ContractService contractService;

  @Scheduled(cron = "0 0 0 * * *")
  public void runDailyCycle() {
    if (!clusterJobLock.acquire("contract-cycle")) {
      return;
    }
    LocalDate today = LocalDate.now();
    int restored = contractService.restorePaidToRegistered(today);
    int rolled = contractService.rollForwardOverduePrePayment(today);
    int marked = contractService.markDuePaymentsAsTransferring(today);
    log.info(
        "ContractCycle 전이 완료 PAID→REGISTERED={} pre-payment catch-up={} SCHEDULED→TRANSFERRING={}",
        restored,
        rolled,
        marked);
  }
}
