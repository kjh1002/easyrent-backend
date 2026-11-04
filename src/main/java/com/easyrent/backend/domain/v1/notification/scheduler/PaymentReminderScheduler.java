package com.easyrent.backend.domain.v1.notification.scheduler;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.domain.v1.notification.alimtalk.AlimTalkService;
import com.easyrent.backend.global.scheduling.ClusterJobLock;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 월세 납부일 리마인드 알림톡 스케줄러 (매일 오전 9시).
 *
 * <p>스펙 A그룹 — 사용자가 직접 결제하는 구조이므로 납부일이 다가온 미결제 계약에 결제를 유도한다. 발송 시점은 <b>월세 납부일(nextPaymentDate) 기준 달력
 * 카운팅</b>이다(선정산·영업일 무관).
 *
 * <ul>
 *   <li>A1(D-3): 납부일 3일 전
 *   <li>A2(D-1): 납부일 1일 전
 *   <li>A3(당일): 납부일 당일
 * </ul>
 *
 * <p>발송 대상은 status=REGISTERED(결제 미진행) 계약. 결제 완료 시 SCHEDULED 로 전이하므로 후속 리마인드는 자동 중단된다.
 *
 * <p>A4(당일 송금 예정 안내)는 반대로 결제 완료 계약 대상 — 자정 sweep 으로 TRANSFERRING 이 된 납부일 당일 계약.
 *
 * <p>비용 관리를 위해 A1~A3 개별 발송 여부를 상수로 제어한다(스펙 비용 메모: A2 핵심, A1 은 발송량이 커 기본 생략).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentReminderScheduler {

  private final ClusterJobLock clusterJobLock;

  /** A1(D-3) 발송 여부. 미결제 전원 대상이라 발송량·비용이 커 기본 비활성. */
  private static final boolean SEND_D3 = false;

  /** A2(D-1) 발송 여부. 결제 전환 핵심 리마인드. */
  private static final boolean SEND_RECOMMENDED = true;

  /** A3(납부일 당일) 발송 여부. */
  private static final boolean SEND_DUE = true;

  private final ContractRepository contractRepository;
  private final AlimTalkService alimTalkService;

  @Scheduled(cron = "0 0 9 * * *")
  public void sendPaymentReminders() {
    if (!clusterJobLock.acquire("payment-reminder")) {
      return;
    }
    LocalDate today = LocalDate.now();
    int dueCount = 0;
    int recommendedCount = 0;
    int d3Count = 0;
    int duePaidCount = 0;

    // A3: 납부일 당일
    if (SEND_DUE) {
      for (Contract c :
          contractRepository.findByStatusAndNextPaymentDateWithUser(
              ContractStatus.REGISTERED, today)) {
        alimTalkService.sendReminderDue(c);
        dueCount++;
      }
    }

    // A4: 납부일 당일, 결제 완료 건
    for (Contract c :
        contractRepository.findByStatusAndNextPaymentDateWithUser(
            ContractStatus.TRANSFERRING, today)) {
      alimTalkService.sendDuePaid(c);
      duePaidCount++;
    }

    // A2: 납부일 1일 전 (달력 기준)
    if (SEND_RECOMMENDED) {
      for (Contract c :
          contractRepository.findByStatusAndNextPaymentDateWithUser(
              ContractStatus.REGISTERED, today.plusDays(1))) {
        alimTalkService.sendReminderRecommended(c);
        recommendedCount++;
      }
    }

    // A1: 납부일 3일 전 (달력 기준)
    if (SEND_D3) {
      for (Contract c :
          contractRepository.findByStatusAndNextPaymentDateWithUser(
              ContractStatus.REGISTERED, today.plusDays(3))) {
        alimTalkService.sendReminderD3(c);
        d3Count++;
      }
    }

    log.info(
        "✅ 월세 리마인드 알림톡 — A3(당일) {}건, A4(당일 결제완료) {}건, A2(D-1) {}건, A1(D-3) {}건",
        dueCount,
        duePaidCount,
        recommendedCount,
        d3Count);
  }
}
