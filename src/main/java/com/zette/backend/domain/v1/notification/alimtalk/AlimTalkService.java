package com.zette.backend.domain.v1.notification.alimtalk;

import com.zette.backend.domain.v1.contract.entity.Contract;
import com.zette.backend.domain.v1.payment.entity.Payment;
import com.zette.backend.domain.v1.user.entity.User;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.LinkedHashMap;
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
 * <p>FCM 알림과 동일하게 <b>트랜잭션 커밋 이후 비동기</b>로 발송한다 — 알림톡 네트워크 지연이 거래 트랜잭션을 늘리지 않고, 롤백 시 발송이 누출되지 않는다.
 *
 * <p>수신 휴대폰이 없는 사용자(재가입 직후 등)는 발송을 건너뛴다. B1/B2 는 사용자 알림 설정을 따르고, 그 외(C1·D1·D2·E1)는 거래·보안 필수 안내로 설정과
 * 무관하게 발송한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AlimTalkService {

  private final AlimTalkAsyncSender alimTalkAsyncSender;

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

    String fallback =
        String.format(
            "[제때] 결제가 완료됐어요\n\n%s님, 월세 결제가 완료됐어요.\n· 납부일: %s\n· 결제금액: %s원\n임대인 계좌로는 납부일에 송금돼요.",
            nvl(user.getName()),
            date(contract.getNextPaymentDate()),
            won(payment.getFinalAmount()));

    enqueue(user, AlimTalkType.PAYMENT_COMPLETE, vars, fallback);
  }

  /** B2. 결제 실패. */
  public void sendPaymentFail(Payment payment) {
    User user = payment.getUser();
    if (!user.getNotificationPaymentFail()) {
      return;
    }
    Map<String, String> vars = new LinkedHashMap<>();
    vars.put("#{고객명}", nvl(user.getName()));

    String fallback =
        String.format(
            "[제때] 결제가 완료되지 못했어요\n\n%s님, 월세 결제가 실패했어요.\n카드 한도와 정보를 확인하신 후 다시 시도해 주세요.",
            nvl(user.getName()));

    enqueue(user, AlimTalkType.PAYMENT_FAIL, vars, fallback);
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

    String fallback =
        String.format(
            "[제때] 임대인에게 송금이 완료됐어요\n\n%s님, %s 월세가 임대인(%s) 계좌로 송금 완료됐어요.\n· 송금액: %s원",
            nvl(user.getName()),
            date(contract.getNextPaymentDate()),
            nvl(contract.getLandlordName()),
            won(nz(payment.getBaseAmount())));

    enqueue(user, AlimTalkType.TRANSFER_COMPLETE, vars, fallback);
  }

  /** D1+D2. 결제 취소 완료 (환불 안내 통합). 사용자 자발적 취소·관리자 환불 모두 이 1건으로 발송. */
  public void sendPaymentCancelled(Payment payment, BigDecimal refundAmount) {
    User user = payment.getUser();
    Contract contract = payment.getContract();
    Map<String, String> vars = new LinkedHashMap<>();
    vars.put("#{고객명}", nvl(user.getName()));
    vars.put("#{납부일}", date(contract.getNextPaymentDate()));
    vars.put("#{환불금액}", won(nz(refundAmount)));

    String fallback =
        String.format(
            "[제때] 결제가 취소됐어요\n\n%s님, %s 월세 결제가 취소됐어요.\n· 결제액: %s원\n카드사 사정에 따라 환불까지 영업일 기준 며칠이 소요될 수 있어요.",
            nvl(user.getName()), date(contract.getNextPaymentDate()), won(nz(refundAmount)));

    enqueue(user, AlimTalkType.PAYMENT_CANCELLED, vars, fallback);
  }

  /** E1. 임대인 계좌 등록·변경 확인. */
  public void sendLandlordAccountRegistered(User user, String landlordName, String accountInfo) {
    Map<String, String> vars = new LinkedHashMap<>();
    vars.put("#{고객명}", nvl(user.getName()));
    vars.put("#{임대인명}", nvl(landlordName));
    vars.put("#{계좌정보}", nvl(accountInfo));

    String fallback =
        String.format(
            "[제때] 임대인 계좌 정보가 등록됐어요\n\n%s님, 송금받을 임대인 계좌가 등록됐어요.\n· 임대인: %s\n· 계좌: %s\n본인이 요청한 것이 아니라면 고객센터로 문의해 주세요.",
            nvl(user.getName()), nvl(landlordName), nvl(accountInfo));

    enqueue(user, AlimTalkType.LANDLORD_ACCOUNT, vars, fallback);
  }

  /** 수신 휴대폰 확인 후 트랜잭션 커밋 시점에 비동기 발송을 예약한다. */
  private void enqueue(
      User user, AlimTalkType type, Map<String, String> variables, String fallbackText) {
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
              alimTalkAsyncSender.sendAsync(phone, type, variables, fallbackText);
            }
          });
    } else {
      alimTalkAsyncSender.sendAsync(phone, type, variables, fallbackText);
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
