package com.easyrent.backend.global.service;

import com.easyrent.backend.domain.v1.notification.entity.Notification;
import java.util.List;
import java.util.Set;

/**
 * FCM 배치 푸시 결과.
 *
 * @param successCount FCM이 성공으로 응답한 메시지 수
 * @param failureCount FCM이 실패로 응답한 메시지 수 (네트워크 예외 + UNREGISTERED 등 영구 실패 포함)
 * @param invalidTokenUserIds 토큰 자체가 무효한 사용자 ID 집합 — DB에서 device_token을 null로 정리해야 함
 * @param retryableNotifications transient 실패(UNAVAILABLE/INTERNAL/QUOTA_EXCEEDED/네트워크 예외)로 분류된 알림 —
 *     호출자가 backoff 후 재시도해야 함. successCount/failureCount에는 이미 포함되어 있으나, 재시도 성공 시 결과는 호출자가 합산.
 */
public record BatchPushResult(
    int successCount,
    int failureCount,
    Set<Long> invalidTokenUserIds,
    List<Notification> retryableNotifications) {

  public static BatchPushResult empty() {
    return new BatchPushResult(0, 0, Set.of(), List.of());
  }
}
