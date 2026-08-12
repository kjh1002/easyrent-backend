package com.easyrent.backend.domain.v1.notification.scheduler;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.PaymentType;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.domain.v1.notification.dto.BatchNotificationRequest;
import com.easyrent.backend.domain.v1.notification.dto.NotificationMessage;
import com.easyrent.backend.domain.v1.notification.service.NotificationService;
import com.easyrent.backend.domain.v1.notification.service.NotificationTemplateService;
import com.easyrent.backend.domain.v1.user.entity.User;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 결제 알림 자동 생성 스케줄러.
 *
 * <p>다음 결제일이 오늘+3일/오늘+1일인 ACTIVE 계약에 대해 알림을 발송한다. PaymentType 별 발송 정책:
 *
 * <ul>
 *   <li>RECURRING: 3일 전 + 1일 전 모두 발송 (자동이체 사전 안내)
 *   <li>ONE_TIME: 3일 전만 발송하되, 메시지가 다름 — 사용자가 직접 송금하므로 작성한 송금 정보를 다시 확인하도록 안내
 * </ul>
 *
 * <p>구현 메모:
 *
 * <ul>
 *   <li>날짜 필터링은 DB(JPQL)에서 수행 — 모든 ACTIVE 계약을 앱에 끌어올리지 않음
 *   <li>JOIN FETCH로 user를 즉시 로드 — N+1 제거
 *   <li>모든 알림을 배치로 모아 단일 트랜잭션 + 단일 FCM sendEach 호출로 처리
 *   <li>PaymentType 분기는 dispatch 루프 안에서 templateChooser 함수로 처리 — DB 쿼리는 한 번만
 * </ul>
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class PaymentNotificationScheduler {

  private final ContractRepository contractRepository;
  private final NotificationService notificationService;
  private final NotificationTemplateService templateService;

  /**
   * 결제 3일 전 알림. 다음 결제일이 3일 후인 계약에 대해 발송. PaymentType 에 따라 템플릿이 분기된다.
   *
   * <ul>
   *   <li>RECURRING → PAYMENT_3DAYS_BEFORE (자동이체 사전 안내)
   *   <li>ONE_TIME → PAYMENT_3DAYS_BEFORE_ONE_TIME (송금 정보 재확인 안내)
   * </ul>
   */
  public void sendPayment3DaysNotification() {
    LocalDate targetDate = LocalDate.now().plusDays(3);
    dispatch(
        targetDate,
        contract ->
            Optional.of(
                contract.getPaymentType() == PaymentType.ONE_TIME
                    ? "PAYMENT_3DAYS_BEFORE_ONE_TIME"
                    : "PAYMENT_3DAYS_BEFORE"),
        User::getNotificationPayment3days,
        "3일 전");
  }

  /**
   * 결제 1일 전 알림 (매일 오전 9시 실행). 다음 결제일이 1일 후인 RECURRING 계약에만 발송한다. ONE_TIME 은 사용자가 이미 3일 전 안내에서 송금
   * 정보를 확인했고 직접 송금하는 흐름이므로 추가 1일 전 알림은 보내지 않는다.
   */
  @Scheduled(cron = "0 0 9 * * *")
  public void sendPayment1DayNotification() {
    LocalDate targetDate = LocalDate.now().plusDays(1);
    dispatch(
        targetDate,
        contract ->
            contract.getPaymentType() == PaymentType.RECURRING
                ? Optional.of("PAYMENT_1DAY_BEFORE")
                : Optional.empty(),
        User::getNotificationPayment1day,
        "1일 전");
  }

  /**
   * 공통 발송 로직.
   *
   * @param targetDate 결제 예정일
   * @param templateChooser 계약별 사용할 템플릿 코드를 반환. {@code Optional.empty()} 면 해당 계약은 skip (예: 1-day
   *     경로에서 ONE_TIME 제외)
   * @param userPreferenceCheck 사용자별 알림 설정 토글 (true 이어야 발송)
   * @param logLabel 로그용 라벨 ("3일 전" / "1일 전")
   */
  private void dispatch(
      LocalDate targetDate,
      Function<Contract, Optional<String>> templateChooser,
      Predicate<User> userPreferenceCheck,
      String logLabel) {
    List<Contract> contracts =
        contractRepository.findByStatusAndNextPaymentDateWithUser(
            Contract.ContractStatus.SCHEDULED, targetDate);

    List<BatchNotificationRequest> batch = new ArrayList<>(contracts.size());
    int skippedByType = 0;
    for (Contract contract : contracts) {
      User user = contract.getUser();

      // 사전 필터링: DB INSERT 자체를 절약
      if (!userPreferenceCheck.test(user)) {
        continue;
      }

      Optional<String> templateCodeOpt = templateChooser.apply(contract);
      if (templateCodeOpt.isEmpty()) {
        skippedByType++;
        continue;
      }
      String templateCode = templateCodeOpt.get();

      try {
        Map<String, String> variables = new HashMap<>();
        variables.put("address", contract.getPropertyAddress());
        variables.put("amount", String.format("%,d", contract.getRentAmount().intValue()));
        variables.put("paymentDate", contract.getNextPaymentDate().toString());

        NotificationMessage message = templateService.createMessage(templateCode, variables);

        batch.add(
            new BatchNotificationRequest(
                user,
                message.getType(),
                message.getTitle(),
                message.getMessage(),
                contract.getId(),
                "CONTRACT"));
      } catch (Exception e) {
        log.error("❌ 결제 {} 알림 준비 실패 (계약 ID: {}): {}", logLabel, contract.getId(), e.getMessage());
      }
    }

    notificationService.createAndSendBatchNotifications(batch);

    log.info(
        "✅ 결제 {} 알림 배치 등록 완료: {} 건 (대상 계약: {}개, PaymentType 정책으로 skip: {}건)",
        logLabel,
        batch.size(),
        contracts.size(),
        skippedByType);
  }
}
