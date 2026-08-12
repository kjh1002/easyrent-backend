package com.easyrent.backend.domain.v1.admin.dto;

import com.easyrent.backend.domain.v1.notification.entity.Notification.NotificationType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Data;

/** 알림 템플릿 생성/수정 요청 DTO */
@Data
public class NotificationTemplateRequest {

  @NotBlank(message = "템플릿 코드는 필수입니다")
  private String templateCode;

  @NotBlank(message = "템플릿 이름은 필수입니다")
  private String templateName;

  @NotNull(message = "알림 타입은 필수입니다")
  private NotificationType notificationType;

  @NotBlank(message = "제목은 필수입니다")
  private String title;

  @NotBlank(message = "메시지는 필수입니다")
  private String message;

  private List<String> availableVariables;

  private String description;

  private String scheduleCron;
}
