package com.easyrent.backend.domain.v1.admin.dto;

import com.easyrent.backend.domain.v1.notification.entity.Notification.NotificationType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import java.util.Map;
import lombok.Data;

/** 관리자 알림 전송 요청 DTO */
@Data
public class BroadcastNotificationRequest {

  @NotNull(message = "알림 타입은 필수입니다")
  private NotificationType type;

  @NotBlank(message = "제목은 필수입니다")
  private String title;

  @NotBlank(message = "메시지는 필수입니다")
  private String message;

  /** 대상 사용자 ID 목록 (null이면 전체 사용자) */
  private List<Long> targetUserIds;

  /** 템플릿 변수 ({name}, {amount} 등) */
  private Map<String, String> templateVariables;
}
