package com.easyrent.backend.domain.v1.notification.service;

import com.easyrent.backend.domain.v1.notification.entity.Notification;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.service.UserDeviceTokenService;
import com.easyrent.backend.global.config.AsyncConfig;
import com.easyrent.backend.global.service.BatchPushResult;
import com.easyrent.backend.global.service.FcmService;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * FCM 푸시를 트랜잭션 밖에서 비동기로 전송하기 위한 래퍼.
 *
 * <p>{@code @Async}는 self-invocation에서 동작하지 않으므로 NotificationService와 별도 빈으로 분리한다. 호출은 반드시 트랜잭션 커밋
 * 이후에 이루어져야 한다 (NotificationService 참조).
 *
 * <p>배치 경로(sendBatchPushAsync)는 다수 수신자에게 동일/유사 알림을 보내는 스케줄러용. sendEach를 사용해 HTTP/2 multiplexing 이득을
 * 취하고, 응답에서 무효 토큰을 자동 정리한다. transient 실패(UNAVAILABLE/INTERNAL/QUOTA_EXCEEDED/네트워크)는 짧은 backoff로 최대
 * 2회 재시도한다 (총 3회 시도). 멱등성은 FcmService.buildMessage 의 collapseKey 로 보강.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationAsyncSender {

  /** Phase 1 인메모리 재시도 backoff (ms). 길이만큼 재시도하므로 총 시도 횟수 = backoff 길이 + 1. */
  private static final long[] RETRY_BACKOFF_MS = {250L, 500L};

  private final FcmService fcmService;
  private final UserDeviceTokenService userDeviceTokenService;

  /** 단건 비동기 전송. 결제 완료/실패 등 호출당 1명에게 보내는 경우 사용. */
  @Async(AsyncConfig.FCM_EXECUTOR)
  public void sendPushAsync(User user, Notification notification) {
    fcmService.sendPushNotification(user, notification);
  }

  /**
   * 배치 비동기 전송 + transient 재시도 + 무효 토큰 자동 정리.
   *
   * <p>FCM 응답에서 영구 실패(UNREGISTERED 등)로 분류된 사용자의 device_token을 NULL로 업데이트한다. 이로써 다음 알림 발송 시 FCM 호출
   * 자체가 사전 필터링되어 절약된다. transient 실패분만 추려 backoff 후 재시도하며, 한계 도달 시 포기 로그를 남긴다 (Phase 1은 인메모리 한정).
   */
  @Async(AsyncConfig.FCM_EXECUTOR)
  public void sendBatchPushAsync(List<Notification> notifications) {
    if (notifications == null || notifications.isEmpty()) return;

    List<Notification> current = notifications;
    Set<Long> aggregatedInvalidTokens = new HashSet<>();

    for (int attempt = 0; attempt <= RETRY_BACKOFF_MS.length; attempt++) {
      BatchPushResult result = fcmService.sendBatchPushNotification(current);
      aggregatedInvalidTokens.addAll(result.invalidTokenUserIds());

      List<Notification> retryable = result.retryableNotifications();
      if (retryable.isEmpty()) {
        break;
      }

      if (attempt == RETRY_BACKOFF_MS.length) {
        // 마지막 시도였는데도 transient 실패가 남음 → Phase 1에서는 포기
        log.warn("FCM 배치 재시도 한계 도달 — 포기한 알림 {}건 (Phase 2 DB 큐 도입 시 영구화 대상)", retryable.size());
        break;
      }

      try {
        Thread.sleep(RETRY_BACKOFF_MS[attempt]);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        log.warn("FCM 재시도 backoff 중 인터럽트 — 남은 알림 {}건 포기", retryable.size());
        break;
      }
      log.info(
          "🔁 FCM 배치 재시도 {}/{} — 대상 {}건", attempt + 1, RETRY_BACKOFF_MS.length, retryable.size());
      current = retryable;
    }

    if (!aggregatedInvalidTokens.isEmpty()) {
      userDeviceTokenService.clearDeviceTokens(aggregatedInvalidTokens);
    }
  }
}
