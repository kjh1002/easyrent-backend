package com.easyrent.backend.domain.v1.notification.service;

import com.easyrent.backend.domain.v1.notification.dto.BatchNotificationRequest;
import com.easyrent.backend.domain.v1.notification.entity.Notification;
import com.easyrent.backend.domain.v1.notification.entity.Notification.NotificationType;
import com.easyrent.backend.domain.v1.notification.repository.NotificationRepository;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.user.entity.User;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 앱 내 알림함 알림 생성 서비스. (FCM 푸시는 제거 — 외부 발송은 알림톡·문자로 한다) */
@Service
@RequiredArgsConstructor
public class NotificationService {

  private final NotificationRepository notificationRepository;

  /**
   * 알림 생성 (단건)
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
    return notificationRepository.save(
        Notification.builder()
            .user(user)
            .notificationType(type)
            .title(title)
            .message(message)
            .relatedId(relatedId)
            .relatedType(relatedType)
            .build());
  }

  /**
   * 배치 알림 생성. 모든 Notification을 동일 트랜잭션에서 saveAll로 INSERT한다.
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

    return notificationRepository.saveAll(entities);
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
