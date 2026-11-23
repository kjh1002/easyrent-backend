package com.easyrent.backend.domain.v1.notification.alimtalk;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.user.entity.User;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.StringUtils;

/**
 * 카카오 알림톡 발송 서비스. 거래 이벤트(결제·송금·취소·환불·계좌등록) 발생 지점에서 호출하면 해당 유형의 알림톡을 발송한다.
 *
 * <p><b>트랜잭션 커밋 이후 비동기</b>로 발송한다 — 알림톡 네트워크 지연이 거래 트랜잭션을 늘리지 않고, 롤백 시 발송이 누출되지 않는다.
 *
 * <p>수신 휴대폰이 없는 사용자(재가입 직후 등)는 발송을 건너뛴다. A1·A2·B1·B2 는 사용자 알림 설정을 따르고, A3·A4(납부일 당일)·C1·D1·D2·E1 은
 * 거래·보안 필수 안내로 설정과 무관하게 발송한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AlimTalkService {

  private final AlimTalkAsyncSender alimTalkAsyncSender;

  /** A1. 월세일 사전 리마인드 (미결제 + 납부일 D-3). */
  public void sendReminderD3(Contract contract) {
    User user = contract.getUser();
    if (!user.getNotificationPayment3days()) {
      return;
    }
    Map<String, String> vars = new LinkedHashMap<>();
    vars.put("#{고객명}", nvl(user.getName()));
    vars.put("#{납부일}", date(contract.getNextPaymentDate()));

    enqueue(user, AlimTalkType.PAYMENT_REMIND_D3, vars);
  }

  /** A2. 납부일 1일 전 리마인드 (미결제, 달력 기준 D-1). */
  public void sendReminderRecommended(Contract contract) {
    User user = contract.getUser();
    if (!user.getNotificationPayment1day()) {
      return;
    }
    Map<String, String> vars = new LinkedHashMap<>();
    vars.put("#{고객명}", nvl(user.getName()));
    vars.put("#{납부일}", date(contract.getNextPaymentDate()));

    enqueue(user, AlimTalkType.PAYMENT_REMIND_RECOMMENDED, vars);
  }

  /** A3. 납부일 당일 미결제 안내 (미결제 + 납부일 당일). 필수 안내 — 알림 설정과 무관하게 발송. */
  public void sendReminderDue(Contract contract) {
    User user = contract.getUser();
    Map<String, String> vars = new LinkedHashMap<>();
    vars.put("#{고객명}", nvl(user.getName()));
    vars.put("#{납부일}", date(contract.getNextPaymentDate()));

    enqueue(user, AlimTalkType.PAYMENT_REMIND_DUE, vars);
  }

  /** A4. 납부일 당일 송금 예정 안내 (결제 완료 + 납부일 당일). 필수 안내 — 알림 설정과 무관하게 발송. */
  public void sendDuePaid(Contract contract) {
    User user = contract.getUser();
    Map<String, String> vars = new LinkedHashMap<>();
    vars.put("#{고객명}", nvl(user.getName()));
    vars.put("#{납부일}", date(contract.getNextPaymentDate()));

    enqueue(user, AlimTalkType.PAYMENT_DUE_PAID, vars);
  }

  /** 관리자 확인용 — 리마인드 알림톡 A1~A4 를 해당 회원에게 시험 발송한다. 납부일은 각 안내 시점에 맞춘 예시 날짜. */
  public List<AlimTalkType> sendReminderSamples(User user) {
    LocalDate today = LocalDate.now();
    Map<AlimTalkType, LocalDate> dueDates = new LinkedHashMap<>();
    dueDates.put(AlimTalkType.PAYMENT_REMIND_D3, today.plusDays(3));
    dueDates.put(AlimTalkType.PAYMENT_REMIND_RECOMMENDED, today.plusDays(1));
    dueDates.put(AlimTalkType.PAYMENT_REMIND_DUE, today);
    dueDates.put(AlimTalkType.PAYMENT_DUE_PAID, today);
    dueDates.forEach(
        (type, due) -> {
          Map<String, String> vars = new LinkedHashMap<>();
          vars.put("#{고객명}", nvl(user.getName()));
          vars.put("#{납부일}", date(due));
          enqueue(user, type, vars);
        });
    return List.copyOf(dueDates.keySet());
  }

  /** B1. 결제 완료. */
  public void sendPaymentComplete(Payment payment) {
    User user = payment.getUser();
    if (!user.getNotificationPaymentComplete()) {
      return;
    }
    Contract contract = payment.getContract();

    Map<String, String> vars = new LinkedHashMap<>();
    vars.put("#{고객명}", nvl(user.getName()));
    vars.put("#{납부일}", date(contract.getNextPaymentDate()));
    vars.put("#{결제금액}", won(payment.getFinalAmount()));

    enqueue(user, AlimTalkType.PAYMENT_COMPLETE, vars);
  }

  /** B2. 결제 실패. */
  public void sendPaymentFail(Payment payment) {
    User user = payment.getUser();
    if (!user.getNotificationPaymentFail()) {
      return;
    }
    Map<String, String> vars = new LinkedHashMap<>();
    vars.put("#{고객명}", nvl(user.getName()));

    enqueue(user, AlimTalkType.PAYMENT_FAIL, vars);
  }

  /** C1. 임대인 송금 완료. */
  public void sendTransferComplete(Payment payment) {
    User user = payment.getUser();
    Contract contract = payment.getContract();
    Map<String, String> vars = new LinkedHashMap<>();
    vars.put("#{고객명}", nvl(user.getName()));
    vars.put("#{납부일}", date(contract.getNextPaymentDate()));
    vars.put("#{임대인명}", nvl(contract.getLandlordName()));
    vars.put("#{원금}", won(nz(payment.getBaseAmount())));

    enqueue(user, AlimTalkType.TRANSFER_COMPLETE, vars);
  }

  /** C2. 임대인 송금 실패 — 계좌 정보 확인 요청. 필수 안내 — 알림 설정과 무관하게 발송. */
  public void sendTransferFailed(Payment payment) {
    User user = payment.getUser();
    Contract contract = payment.getContract();
    Map<String, String> vars = new LinkedHashMap<>();
    vars.put("#{고객명}", nvl(user.getName()));
    vars.put("#{납부일}", date(contract.getNextPaymentDate()));
    vars.put("#{임대인명}", nvl(contract.getLandlordName()));
    vars.put("#{원금}", won(nz(payment.getBaseAmount())));
    vars.put("#{실패사유}", nvl(payment.getTransferFailReason()));

    enqueue(user, AlimTalkType.TRANSFER_FAILED, vars);
  }

  /** D1+D2. 결제 취소 완료 (환불 안내 통합). 사용자 자발적 취소·관리자 환불 모두 이 1건으로 발송. */
  public void sendPaymentCancelled(Payment payment, BigDecimal refundAmount) {
    User user = payment.getUser();
    Contract contract = payment.getContract();
    Map<String, String> vars = new LinkedHashMap<>();
    vars.put("#{고객명}", nvl(user.getName()));
    vars.put("#{납부일}", date(contract.getNextPaymentDate()));
    vars.put("#{환불금액}", won(nz(refundAmount)));

    enqueue(user, AlimTalkType.PAYMENT_CANCELLED, vars);
  }

  /** E1. 임대인 계좌 등록·변경 확인. */
  public void sendLandlordAccountRegistered(User user, String landlordName, String accountInfo) {
    Map<String, String> vars = new LinkedHashMap<>();
    vars.put("#{고객명}", nvl(user.getName()));
    vars.put("#{임대인명}", nvl(landlordName));
    vars.put("#{계좌정보}", nvl(accountInfo));

    enqueue(user, AlimTalkType.LANDLORD_ACCOUNT, vars);
  }

  /** 수신 휴대폰 확인 후 트랜잭션 커밋 시점에 비동기 발송을 예약한다. */
  private void enqueue(User user, AlimTalkType type, Map<String, String> variables) {
    String phone = user.getPhone();
    if (!StringUtils.hasText(phone)) {
      log.warn("알림톡 수신 휴대폰 없음 — 발송 생략. userId={}, type={}", user.getId(), type);
      return;
    }
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              alimTalkAsyncSender.sendAsync(phone, type, variables);
            }
          });
    } else {
      alimTalkAsyncSender.sendAsync(phone, type, variables);
    }
  }

  private static BigDecimal nz(BigDecimal v) {
    return v != null ? v : BigDecimal.ZERO;
  }

  private static String nvl(String v) {
    return v != null ? v : "";
  }

  private static String won(BigDecimal v) {
    return String.format("%,d", nz(v).longValue());
  }

  private static String date(LocalDate d) {
    return d != null ? d.toString() : "";
  }
}
