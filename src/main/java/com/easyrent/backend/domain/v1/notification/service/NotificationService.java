package com.easyrent.backend.domain.v1.notification.service;

import com.easyrent.backend.domain.v1.notification.dto.BatchNotificationRequest;
import com.easyrent.backend.domain.v1.notification.entity.Notification;
import com.easyrent.backend.domain.v1.notification.entity.Notification.NotificationType;
import com.easyrent.backend.domain.v1.notification.repository.NotificationRepository;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.user.entity.User;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.hibernate.Hibernate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * 알림 생성 및 FCM 푸시 전송 서비스.
 *
 * <p>DB 저장은 트랜잭션 안에서 동기로, FCM 푸시는 트랜잭션 커밋 이후 비동기로 분리. 이렇게 하면:
 *
 * <ul>
 *   <li>FCM 네트워크 지연이 DB 트랜잭션 보유 시간을 늘리지 않음
 *   <li>스케줄러/요청 스레드가 FCM 응답을 기다리지 않고 즉시 반환
 *   <li>트랜잭션 롤백 시 FCM이 발사되지 않아 "DB는 실패했는데 푸시는 갔다"는 불일치를 방지
 * </ul>
 *
 * <p>다수 수신자에게 한 번에 보낼 때는 createAndSendBatchNotifications를 사용하면 단일 트랜잭션 + 단일 FCM sendEach 배치 호출로
 * 처리되어 처리 시간이 대폭 단축된다.
 */
@Service
@RequiredArgsConstructor
public class NotificationService {

  private final NotificationRepository notificationRepository;
  private final NotificationAsyncSender notificationAsyncSender;

  /**
   * 알림 생성 및 FCM 푸시 전송 (단건)
   *
   * @param user 수신 사용자
   * @param type 알림 타입
   * @param title 알림 제목
   * @param message 알림 내용
   * @param relatedId 관련 ID
   * @param relatedType 관련 타입
   * @return 생성된 알림
   */
  @Transactional
  public Notification createAndSendNotification(
      User user,
      NotificationType type,
      String title,
      String message,
      Long relatedId,
      String relatedType) {
    // FCM 푸시는 커밋 후 비동기 스레드에서 user 의 deviceToken·알림설정 필드에 접근한다. user 가 lazy 프록시면
    // 세션이 닫힌 뒤 LazyInitializationException 이 나므로 트랜잭션 안에서 미리 초기화한다.
    Hibernate.initialize(user);

    Notification notification =
        notificationRepository.save(
            Notification.builder()
                .user(user)
                .notificationType(type)
                .title(title)
                .message(message)
                .relatedId(relatedId)
                .relatedType(relatedType)
                .build());

    // 트랜잭션 커밋 이후에만 FCM 발사 — 롤백 시 푸시 누출 방지
    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              notificationAsyncSender.sendPushAsync(user, notification);
            }
          });
    } else {
      // 트랜잭션 컨텍스트가 없는 경우 (테스트 등) 즉시 비동기 전송
      notificationAsyncSender.sendPushAsync(user, notification);
    }

    return notification;
  }

  /**
   * 배치 알림 생성 및 FCM 푸시 전송.
   *
   * <p>모든 Notification을 동일 트랜잭션에서 saveAll로 INSERT하고, 커밋 이후 단일 sendEach 배치로 FCM에 푸시한다.
   *
   * <p>호출자(스케줄러 등)는 사전에 알림 설정/토큰 유무를 신경 쓰지 않아도 된다 — FCM 단계에서 다시 필터링된다. 다만 호출자가
   * notificationCouponExpire 같은 도메인 토글로 미리 거를 수 있다면 DB INSERT도 절약되므로 가급적 선거름을 권장한다.
   *
   * @param requests 발송 요청 목록
   * @return 저장된 Notification 목록 (빈 리스트 가능)
   */
  @Transactional
  public List<Notification> createAndSendBatchNotifications(
      List<BatchNotificationRequest> requests) {
    if (requests == null || requests.isEmpty()) {
      return List.of();
    }

    List<Notification> entities =
        requests.stream()
            .map(
                r ->
                    Notification.builder()
                        .user(r.user())
                        .notificationType(r.type())
                        .title(r.title())
                        .message(r.message())
                        .relatedId(r.relatedId())
                        .relatedType(r.relatedType())
                        .build())
            .toList();

    List<Notification> saved = notificationRepository.saveAll(entities);

    if (TransactionSynchronizationManager.isSynchronizationActive()) {
      TransactionSynchronizationManager.registerSynchronization(
          new TransactionSynchronization() {
            @Override
            public void afterCommit() {
              notificationAsyncSender.sendBatchPushAsync(saved);
            }
          });
    } else {
      notificationAsyncSender.sendBatchPushAsync(saved);
    }

    return saved;
  }

  /**
   * 결제 완료 알림 생성 및 전송
   *
   * @param payment 결제 정보
   */
  @Transactional
  public void sendPaymentSuccessNotification(Payment payment) {
    if (!payment.getUser().getNotificationPaymentComplete()) {
      return;
    }

    String message =
        String.format(
            "%s가 완료되었습니다. (%s원)",
            payment.getOrderName(), String.format("%,d", payment.getFinalAmount().intValue()));

    createAndSendNotification(
        payment.getUser(),
        NotificationType.PAYMENT_COMPLETE,
        "결제 완료",
        message,
        payment.getId(),
        "PAYMENT");
  }

  /**
   * 결제 실패 알림 생성 및 전송
   *
   * @param payment 결제 정보
   */
  @Transactional
  public void sendPaymentFailNotification(Payment payment) {
    if (!payment.getUser().getNotificationPaymentFail()) {
      return;
    }

    String message = String.format("%s에 실패했습니다. 결제 수단을 확인해주세요.", payment.getOrderName());

    createAndSendNotification(
        payment.getUser(),
        NotificationType.PAYMENT_FAIL,
        "결제 실패",
        message,
        payment.getId(),
        "PAYMENT");
  }
}
