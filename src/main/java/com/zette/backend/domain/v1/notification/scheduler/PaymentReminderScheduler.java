package com.zette.backend.domain.v1.notification.scheduler;

import com.zette.backend.domain.v1.contract.entity.Contract;
import com.zette.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.zette.backend.domain.v1.contract.repository.ContractRepository;
import com.zette.backend.domain.v1.notification.alimtalk.AlimTalkService;
import com.zette.backend.domain.v1.payment.service.PreSettlementService;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 미결제(REGISTERED) 계약의 월세 납부 리마인드 알림톡 스케줄러 (매일 오전 9시).
 *
 * <p>스펙 A그룹 — 사용자가 직접 결제하는 구조이므로 납부일이 다가온 미결제 계약에 결제를 유도한다.
 *
 * <ul>
 *   <li>A1(D-3): 납부일 3일 전 사전 안내
 *   <li>A2(권장결제일): 납부일 직전 영업일 — 이 날까지 결제하면 수수료 2.5%
 *   <li>A3(당일): 납부일 당일 미결제 안내
 * </ul>
 *
 * <p>발송 대상은 status=REGISTERED(결제 미진행) 계약. 결제 완료 시 SCHEDULED 로 전이하므로 후속 리마인드는 자동 중단된다.
 *
 * <p>비용 관리를 위해 A1~A3 개별 발송 여부를 상수로 제어한다(스펙 비용 메모: A2 핵심, A1 은 발송량이 커 기본 생략). 한 계약이 같은 날 여러 조건에
 * 걸리면(연휴로 D-3 과 권장결제일이 겹치는 등) 우선순위 A3 &gt; A2 &gt; A1 로 1건만 발송한다.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentReminderScheduler {

  /** A1(D-3) 발송 여부. 미결제 전원 대상이라 발송량·비용이 커 기본 비활성. */
  private static final boolean SEND_D3 = false;

  /** A2(권장결제일) 발송 여부. 결제 전환 핵심 리마인드. */
  private static final boolean SEND_RECOMMENDED = true;

  /** A3(납부일 당일) 발송 여부. */
  private static final boolean SEND_DUE = true;

  private final ContractRepository contractRepository;
  private final AlimTalkService alimTalkService;
  private final PreSettlementService preSettlementService;

  @Scheduled(cron = "0 0 9 * * *")
  public void sendPaymentReminders() {
    LocalDate today = LocalDate.now();
    Set<Long> notified = new HashSet<>();
    int dueCount = 0;
    int recommendedCount = 0;
    int d3Count = 0;

    // A3: 납부일 당일 미결제
    if (SEND_DUE) {
      for (Contract c :
          contractRepository.findByStatusAndNextPaymentDateWithUser(
              ContractStatus.REGISTERED, today)) {
        if (notified.add(c.getId())) {
          alimTalkService.sendReminderDue(c);
          dueCount++;
        }
      }
    }

    // A2: 권장결제일(=오늘). today 가 영업일이고 납부일이 (오늘, 오늘 이후 첫 영업일] 구간인 계약이 대상
    // — 이 구간이면 납부일 직전 영업일이 정확히 오늘이 된다.
    if (SEND_RECOMMENDED && preSettlementService.isBusinessDay(today)) {
      LocalDate nextBusinessDay = firstBusinessDayAfter(today);
      for (Contract c :
          contractRepository.findByStatusAndNextPaymentDateBetweenWithUser(
              ContractStatus.REGISTERED, today.plusDays(1), nextBusinessDay)) {
        if (notified.add(c.getId())) {
          alimTalkService.sendReminderRecommended(c);
          recommendedCount++;
        }
      }
    }

    // A1: 납부일 D-3
    if (SEND_D3) {
      for (Contract c :
          contractRepository.findByStatusAndNextPaymentDateWithUser(
              ContractStatus.REGISTERED, today.plusDays(3))) {
        if (notified.add(c.getId())) {
          alimTalkService.sendReminderD3(c);
          d3Count++;
        }
      }
    }

    log.info(
        "✅ 월세 리마인드 알림톡 — A3(당일) {}건, A2(권장결제일) {}건, A1(D-3) {}건",
        dueCount,
        recommendedCount,
        d3Count);
  }

  /** d 이후 첫 영업일(주말·공휴일 제외). */
  private LocalDate firstBusinessDayAfter(LocalDate d) {
    LocalDate next = d.plusDays(1);
    while (!preSettlementService.isBusinessDay(next)) {
      next = next.plusDays(1);
    }
    return next;
  }
}
