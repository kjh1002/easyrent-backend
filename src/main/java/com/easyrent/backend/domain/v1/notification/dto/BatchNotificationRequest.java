package com.easyrent.backend.domain.v1.notification.dto;

import com.easyrent.backend.domain.v1.notification.entity.Notification.NotificationType;
import com.easyrent.backend.domain.v1.user.entity.User;

/**
 * 배치 알림 발송 요청. 스케줄러 등이 다수의 수신자에게 한 번에 알림을 보낼 때 사용한다.
 *
 * <p>NotificationService.createAndSendBatchNotifications가 이 리스트를 받아 동일 트랜잭션에서 모든 Notification을
 * INSERT하고, 커밋 이후 단일 FCM sendEach 배치로 푸시한다.
 */
public record BatchNotificationRequest(
    User user,
    NotificationType type,
    String title,
    String message,
    Long relatedId,
    String relatedType) {}
