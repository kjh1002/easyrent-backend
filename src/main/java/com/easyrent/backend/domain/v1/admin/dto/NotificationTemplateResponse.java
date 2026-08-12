package com.easyrent.backend.domain.v1.admin.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.easyrent.backend.domain.v1.notification.entity.Notification.NotificationType;
import java.time.LocalDateTime;
import java.util.List;
import lombok.Builder;
import lombok.Data;

/** 알림 템플릿 응답 DTO */
@Data
@Builder
public class NotificationTemplateResponse {

  private Long id;
  private String templateCode;
  private String templateName;
  private NotificationType notificationType;
  private String title;
  private String message;
  private List<String> availableVariables;
  private Boolean isActive;
  private String description;
  private String scheduleCron;

  @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
  private LocalDateTime createdAt;

  @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
  private LocalDateTime updatedAt;
}
