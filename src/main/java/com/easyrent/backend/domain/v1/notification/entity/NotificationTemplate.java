package com.easyrent.backend.domain.v1.notification.entity;

import com.easyrent.backend.domain.v1.notification.entity.Notification.NotificationType;
import com.easyrent.backend.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 알림 템플릿 엔티티 */
@Entity
@Table(name = "notification_templates")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class NotificationTemplate extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  /** 템플릿 코드 (PAYMENT_3DAYS_BEFORE 등) */
  @Column(nullable = false, unique = true, length = 50, name = "template_code")
  private String templateCode;

  /** 템플릿 이름 */
  @Column(nullable = false, length = 100, name = "template_name")
  private String templateName;

  /** 알림 타입 */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 50, name = "notification_type")
  private NotificationType notificationType;

  /** 알림 제목 */
  @Column(nullable = false, length = 100)
  private String title;

  /** 알림 내용 (변수 포함) */
  @Column(nullable = false, columnDefinition = "TEXT")
  private String message;

  /** 사용 가능한 변수 (JSON 형태) */
  @Column(columnDefinition = "TEXT", name = "available_variables")
  private String availableVariables;

  /** 활성화 여부 */
  @Column(nullable = false, name = "is_active")
  private Boolean isActive = true;

  /** 템플릿 설명 */
  @Column(columnDefinition = "TEXT")
  private String description;

  /** 스케줄 Cron 표현식 (예: "0 0 9 * * *" = 매일 오전 9시) */
  @Column(length = 50, name = "schedule_cron")
  private String scheduleCron;

  @Builder
  public NotificationTemplate(
      String templateCode,
      String templateName,
      NotificationType notificationType,
      String title,
      String message,
      String availableVariables,
      Boolean isActive,
      String description,
      String scheduleCron) {
    this.templateCode = templateCode;
    this.templateName = templateName;
    this.notificationType = notificationType;
    this.title = title;
    this.message = message;
    this.availableVariables = availableVariables;
    this.isActive = isActive != null ? isActive : true;
    this.description = description;
    this.scheduleCron = scheduleCron;
  }
}
