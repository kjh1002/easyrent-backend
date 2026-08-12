package com.easyrent.backend.domain.v1.notification.dto;

import com.easyrent.backend.domain.v1.notification.entity.Notification.NotificationType;
import lombok.AllArgsConstructor;
import lombok.Data;

/** 알림 메시지 DTO */
@Data
@AllArgsConstructor
public class NotificationMessage {

  private NotificationType type;
  private String title;
  private String message;
}
