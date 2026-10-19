package com.easyrent.backend.domain.v1.notification.entity;

import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "notifications")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notification extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 50, name = "notification_type")
  private NotificationType notificationType;

  @Column(nullable = false, length = 100)
  private String title;

  @Column(nullable = false, length = 500)
  private String message;

  @Column(name = "related_id")
  private Long relatedId;

  @Column(length = 20, name = "related_type")
  private String relatedType;

  @Column(nullable = false, name = "is_read")
  private Boolean isRead = false;

  @Column(name = "read_at")
  private LocalDateTime readAt;

  @Column(name = "sent_at")
  private LocalDateTime sentAt;

  @Builder
  public Notification(
      User user,
      NotificationType notificationType,
      String title,
      String message,
      Long relatedId,
      String relatedType) {
    this.user = user;
    this.notificationType = notificationType;
    this.title = title;
    this.message = message;
    this.relatedId = relatedId;
    this.relatedType = relatedType;
    this.sentAt = LocalDateTime.now();
  }

  public enum NotificationType {
    PAYMENT_COMPLETE,
    PAYMENT_FAIL,
    PAYMENT_UPCOMING,
    PAYMENT_CHANGE,
    COUPON_EXPIRE,
    EVENT,
    ANNOUNCEMENT,
    MARKETING,
    CONTRACT_REVIEW,
    DORMANCY,
    /** 광고성 수신 동의·철회 처리 결과 통지, 2년 주기 재확인 안내 (법정 통지 — 토글 무관) */
    MARKETING_CONSENT
  }
}
