package com.easyrent.backend.global.service;

import com.easyrent.backend.domain.v1.notification.entity.Notification;
import com.easyrent.backend.domain.v1.notification.entity.Notification.NotificationType;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.google.firebase.FirebaseApp;
import com.google.firebase.messaging.AndroidConfig;
import com.google.firebase.messaging.ApnsConfig;
import com.google.firebase.messaging.Aps;
import com.google.firebase.messaging.ApsAlert;
import com.google.firebase.messaging.BatchResponse;
import com.google.firebase.messaging.FirebaseMessaging;
import com.google.firebase.messaging.FirebaseMessagingException;
import com.google.firebase.messaging.Message;
import com.google.firebase.messaging.MessagingErrorCode;
import com.google.firebase.messaging.SendResponse;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** Firebase Cloud Messaging (FCM) 푸시 알림 전송 서비스 */
@Service
@RequiredArgsConstructor
@Slf4j
public class FcmService {

  /** FCM sendEach 1회 호출 당 최대 메시지 수 (Firebase 제약) */
  private static final int FCM_BATCH_LIMIT = 500;

  /**
   * 단건 FCM 푸시 알림 전송
   *
   * @param user 수신 사용자
   * @param notification 알림 정보
   */
  public void sendPushNotification(User user, Notification notification) {
    if (FirebaseApp.getApps().isEmpty()) {
      log.warn("Firebase가 초기화되지 않았습니다. FCM 푸시를 전송할 수 없습니다.");
      return;
    }
    if (user.getDeviceToken() == null || user.getDeviceToken().isBlank()) {
      return;
    }
    if (!shouldSendNotification(user, notification.getNotificationType())) {
      return;
    }

    try {
      Message message = buildMessage(user, notification);
      FirebaseMessaging.getInstance().send(message);
    } catch (Exception e) {
      log.error("❌ FCM 푸시 전송 실패 - 사용자: {}", user.getId(), e);
    }
  }

  /**
   * 배치 FCM 푸시 알림 전송.
   *
   * <p>FirebaseMessaging.sendEach()를 사용해 한 번에 최대 500건씩 HTTP/2 multiplexing으로 전송한다. 토큰이 없거나 알림 설정이
   * 꺼진 사용자는 사전에 필터링되어 FCM에 호출이 가지 않는다.
   *
   * <p>응답에서 UNREGISTERED / INVALID_ARGUMENT / SENDER_ID_MISMATCH로 분류된 메시지의 사용자 ID는 반환값의
   * invalidTokenUserIds 에 담겨 호출자(NotificationAsyncSender)가 device_token 정리를 수행한다.
   *
   * <p>UNAVAILABLE / INTERNAL / QUOTA_EXCEEDED 등 transient 실패와 sendEach 호출 자체가 던진 예외 케이스는 해당 알림 객체가
   * retryableNotifications에 누적되어 호출자가 backoff 후 재시도할 수 있다. 멱등성은 buildMessage에서
   * collapseKey/apns-collapse-id로 보강된다 (동일 notification.id 의 중복 도착 시 알림 센터에서 합쳐짐).
   *
   * @param notifications 전송할 알림 (각 알림의 user에서 deviceToken을 읽음)
   * @return 성공/실패 카운트 + 무효 토큰 사용자 ID + transient 실패 알림 리스트
   */
  public BatchPushResult sendBatchPushNotification(List<Notification> notifications) {
    if (notifications == null || notifications.isEmpty()) {
      return BatchPushResult.empty();
    }
    if (FirebaseApp.getApps().isEmpty()) {
      log.warn("Firebase가 초기화되지 않았습니다. 배치 푸시를 전송할 수 없습니다.");
      return BatchPushResult.empty();
    }

    List<Message> messages = new ArrayList<>(notifications.size());
    List<Long> sendingUserIds = new ArrayList<>(notifications.size());
    List<Notification> sendingNotifications = new ArrayList<>(notifications.size());

    for (Notification n : notifications) {
      User u = n.getUser();
      if (u == null) continue;
      if (u.getDeviceToken() == null || u.getDeviceToken().isBlank()) continue;
      if (!shouldSendNotification(u, n.getNotificationType())) continue;
      messages.add(buildMessage(u, n));
      sendingUserIds.add(u.getId());
      sendingNotifications.add(n);
    }

    if (messages.isEmpty()) {
      return BatchPushResult.empty();
    }

    int success = 0;
    int failure = 0;
    Set<Long> invalidTokenUserIds = new HashSet<>();
    List<Notification> retryable = new ArrayList<>();

    for (int from = 0; from < messages.size(); from += FCM_BATCH_LIMIT) {
      int to = Math.min(from + FCM_BATCH_LIMIT, messages.size());
      List<Message> chunk = messages.subList(from, to);
      List<Long> chunkUserIds = sendingUserIds.subList(from, to);
      List<Notification> chunkNotifications = sendingNotifications.subList(from, to);

      try {
        BatchResponse resp = FirebaseMessaging.getInstance().sendEach(chunk);
        success += resp.getSuccessCount();
        failure += resp.getFailureCount();

        List<SendResponse> responses = resp.getResponses();
        for (int j = 0; j < responses.size(); j++) {
          SendResponse sr = responses.get(j);
          if (!sr.isSuccessful()) {
            FirebaseMessagingException ex = sr.getException();
            MessagingErrorCode code = ex != null ? ex.getMessagingErrorCode() : null;
            if (isInvalidTokenError(code)) {
              invalidTokenUserIds.add(chunkUserIds.get(j));
            } else if (isTransientError(code)) {
              retryable.add(chunkNotifications.get(j));
            } else {
              log.warn("FCM 배치 영구 실패 - userId: {}, code: {}", chunkUserIds.get(j), code);
            }
          }
        }
      } catch (FirebaseMessagingException e) {
        // 청크 전체가 응답조차 받지 못함 → 네트워크/일시 장애로 간주하여 전체 retryable 처리
        log.error(
            "FCM 배치 sendEach 호출 자체가 실패했습니다 (전체 재시도 큐로 이동). 청크 크기={}, code={}",
            chunk.size(),
            e.getMessagingErrorCode(),
            e);
        failure += chunk.size();
        retryable.addAll(chunkNotifications);
      } catch (Exception e) {
        log.error("FCM 배치 전송 중 예기치 못한 오류 (전체 재시도 큐로 이동). 청크 크기={}", chunk.size(), e);
        failure += chunk.size();
        retryable.addAll(chunkNotifications);
      }
    }

    log.info(
        "📤 FCM 배치 전송 결과 - 성공: {}, 실패: {}, 무효 토큰 정리 대상: {}명, 재시도 대상: {}건",
        success,
        failure,
        invalidTokenUserIds.size(),
        retryable.size());
    return new BatchPushResult(success, failure, invalidTokenUserIds, retryable);
  }

  private Message buildMessage(User user, Notification notification) {
    Message.Builder builder =
        Message.builder()
            .setToken(user.getDeviceToken())
            .setNotification(
                com.google.firebase.messaging.Notification.builder()
                    .setTitle(notification.getTitle())
                    .setBody(notification.getMessage())
                    .build())
            .putData(
                "notificationId",
                notification.getId() != null ? notification.getId().toString() : "")
            .putData("type", notification.getNotificationType().name())
            .putData(
                "relatedId",
                notification.getRelatedId() != null ? notification.getRelatedId().toString() : "")
            .putData(
                "relatedType",
                notification.getRelatedType() != null ? notification.getRelatedType() : "");

    // 멱등성 보강: 동일 notification.id 의 메시지가 재시도로 중복 도착해도
    // 알림 센터에서 1건으로 합쳐지도록 collapse key 부여. (APNs apns-collapse-id 64바이트 제한 충족)
    if (notification.getId() != null) {
      String collapseKey = "notif-" + notification.getId();
      builder.setAndroidConfig(AndroidConfig.builder().setCollapseKey(collapseKey).build());
      // ApnsConfig 를 지정하면 Firebase Admin SDK 는 aps 를 필수로 요구한다("aps must be specified").
      // collapse 헤더만 넣고 aps 를 빠뜨리면 iOS 푸시 빌드가 IllegalArgumentException 으로 실패한다.
      // top-level notification 과 동일한 title/body 를 aps.alert 에 채워 무음 푸시도 방지한다.
      builder.setApnsConfig(
          ApnsConfig.builder()
              .putHeader("apns-collapse-id", collapseKey)
              .setAps(
                  Aps.builder()
                      .setAlert(
                          ApsAlert.builder()
                              .setTitle(notification.getTitle())
                              .setBody(notification.getMessage())
                              .build())
                      .build())
              .build());
    }

    return builder.build();
  }

  /**
   * 영구적으로 무효한 토큰 에러 코드 판별.
   *
   * <ul>
   *   <li>UNREGISTERED: 앱 삭제/토큰 만료로 더 이상 유효하지 않음
   *   <li>INVALID_ARGUMENT: 토큰 포맷 자체가 잘못됨
   *   <li>SENDER_ID_MISMATCH: 토큰이 다른 Firebase 프로젝트용으로 발급됨
   * </ul>
   *
   * 위 코드들은 재시도해도 절대 성공하지 않으므로 DB에서 device_token을 정리해야 한다.
   */
  private boolean isInvalidTokenError(MessagingErrorCode code) {
    return code == MessagingErrorCode.UNREGISTERED
        || code == MessagingErrorCode.INVALID_ARGUMENT
        || code == MessagingErrorCode.SENDER_ID_MISMATCH;
  }

  /**
   * 짧은 backoff로 회복 가능성이 높은 일시 실패 코드 판별.
   *
   * <ul>
   *   <li>UNAVAILABLE: FCM 서버가 일시적으로 응답 불가 (5xx 계열)
   *   <li>INTERNAL: FCM 내부 오류
   *   <li>QUOTA_EXCEEDED: 잠시 쿨다운 후 회복
   *   <li>null: 응답은 실패했지만 error code 미상 → 보수적으로 transient 취급
   * </ul>
   *
   * 그 외 (예: THIRD_PARTY_AUTH_ERROR, APNS 인증서 만료)는 단기 재시도로 회복되지 않으므로 retry 대상에서 제외한다.
   */
  private boolean isTransientError(MessagingErrorCode code) {
    return code == null
        || code == MessagingErrorCode.UNAVAILABLE
        || code == MessagingErrorCode.INTERNAL
        || code == MessagingErrorCode.QUOTA_EXCEEDED;
  }

  /**
   * 사용자 알림 설정 확인
   *
   * @param user 사용자
   * @param type 알림 타입
   * @return 알림 전송 여부
   */
  private boolean shouldSendNotification(User user, NotificationType type) {
    return switch (type) {
      case PAYMENT_UPCOMING ->
          user.getNotificationPayment3days() || user.getNotificationPayment1day();
      case PAYMENT_COMPLETE -> user.getNotificationPaymentComplete();
      case PAYMENT_FAIL -> user.getNotificationPaymentFail();
      case PAYMENT_CHANGE -> user.getNotificationPaymentChange();
        // 쿠폰 만료·이벤트는 광고성 정보 — 광고성 수신 동의가 있어야만 발송
      case COUPON_EXPIRE -> user.getNotificationMarketing() && user.getNotificationCouponExpire();
      case EVENT -> user.getNotificationMarketing() && user.getNotificationEvent();
      case ANNOUNCEMENT -> user.getNotificationAnnouncement();
      case MARKETING -> user.getNotificationMarketing();
        // 계약서 검수 알림은 거래/검수에 직접 영향 — 알림 토글과 무관하게 항상 발송.
      case CONTRACT_REVIEW -> true;
        // 휴면 안내는 정보통신망법 통지 의무 — 토글과 무관하게 발송.
      case DORMANCY -> true;
        // 동의·철회 처리 결과 통지와 2년 재확인은 정보통신망법 통지 의무 — 토글과 무관하게 발송.
      case MARKETING_CONSENT -> true;
    };
  }

  /** 외부에서 invalid 토큰 정리에 사용할 수 있도록 노출 (테스트 친화용) */
  public Collection<Long> filterInvalidTokenUserIds(BatchPushResult result) {
    return result.invalidTokenUserIds();
  }
}
