package com.easyrent.backend.domain.v1.user.entity;

import com.easyrent.backend.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// 휴대폰 유니크는 DB 제약 폐지, 앱 단(status=ACTIVE 한정)에서 enforce.
// 자세한 설계 의도는 UserStatus enum docs 참고.
@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class User extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, length = 100)
  private String email;

  @Column(length = 50)
  private String name;

  @Column(length = 50, name = "display_name")
  private String displayName; // 통장 표시 이름

  @Column(length = 20)
  private String phone;

  @Column(name = "birth")
  private LocalDate birthDate;

  @Column(nullable = false, length = 20)
  private String provider;

  @Column(nullable = false, length = 255, name = "provider_id")
  private String providerId;

  @Column(name = "point_balance", nullable = false)
  private Integer pointBalance = 0;

  @Column(length = 20, name = "referral_code", unique = true)
  private String referralCode;

  /** 회원식별코드: 카카오=K+5자리, 네이버=N+5자리 (예: K4a9F2) */
  @Column(length = 10, name = "member_code", unique = true)
  private String memberCode;

  @Column(name = "referred_by")
  private Long referredBy;

  @Column(nullable = false)
  private Boolean deleted = false;

  /**
   * 계정 상태 — 도메인 단일 출처. legacy {@code deleted} 필드와 동기화 유지 중. ACTIVE: 사용 중 / DORMANT: 1년 미접속 휴면
   * (정보통신망법) / WITHDRAWN: 탈퇴.
   */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private UserStatus status = UserStatus.ACTIVE;

  @Column(name = "deleted_at")
  private LocalDateTime deletedAt;

  @Column(length = 500, name = "withdrawal_reason")
  private String withdrawalReason;

  @Column(length = 500, name = "device_token")
  private String deviceToken;

  @Column(length = 500, name = "refresh_token")
  private String refreshToken;

  @Column(name = "last_login_at")
  private LocalDateTime lastLoginAt;

  /** 휴면 예정 안내 발송 시각. 중복 발송 방지 + 30일 통지 의무 추적용. */
  @Column(name = "dormancy_notice_sent_at")
  private LocalDateTime dormancyNoticeSentAt;

  @Column(length = 20)
  private String role = "USER";

  // 알림 설정
  @Column(name = "notification_payment_3days")
  private Boolean notificationPayment3days = true;

  @Column(name = "notification_payment_1day")
  private Boolean notificationPayment1day = true;

  @Column(name = "notification_payment_complete")
  private Boolean notificationPaymentComplete = true;

  @Column(name = "notification_payment_fail")
  private Boolean notificationPaymentFail = true;

  @Column(name = "notification_payment_change")
  private Boolean notificationPaymentChange = true;

  @Column(name = "notification_coupon_expire")
  private Boolean notificationCouponExpire = true;

  @Column(name = "notification_event")
  private Boolean notificationEvent = true;

  @Column(name = "notification_announcement")
  private Boolean notificationAnnouncement = true;

  @Column(name = "notification_marketing")
  private Boolean notificationMarketing = false;

  @Column(name = "signup_completed", nullable = false)
  private Boolean signupCompleted = false;

  @Builder
  public User(
      String email,
      String name,
      String phone,
      LocalDate birthDate,
      String provider,
      String providerId,
      String referralCode,
      Long referredBy,
      String role,
      Boolean signupCompleted) {
    this.email = email;
    this.name = name;
    this.phone = phone;
    this.birthDate = birthDate;
    this.provider = provider;
    this.providerId = providerId;
    this.referralCode = referralCode;
    this.referredBy = referredBy;
    if (role != null) {
      this.role = role;
    }
    if (signupCompleted != null) {
      this.signupCompleted = signupCompleted;
    }
  }
}
