package com.easyrent.backend.domain.v1.user.entity;

import com.easyrent.backend.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

// 휴대폰 원본(phone)에는 UNIQUE 를 두지 않는다(탈퇴자 row 가 번호를 보관). 대신 미탈퇴 회원만 값을 갖는
// phone_hmac 에 UNIQUE 를 걸어 동시 가입 레이스까지 DB 에서 막는다 (UserPhoneHmacListener 가 자동 계산).
@Entity
@EntityListeners(UserPhoneHmacListener.class)
@Table(
    name = "users",
    uniqueConstraints = @UniqueConstraint(name = "uk_users_phone_hmac", columnNames = "phone_hmac"))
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

  /** 미탈퇴(deleted=false) 회원의 휴대폰 HMAC — 탈퇴 시 null. UNIQUE. */
  @Column(name = "phone_hmac", length = 64)
  private String phoneHmac;

  /** 로드 시점의 phone/deleted — 리스너가 실제로 바뀐 경우에만 phone_hmac 을 다시 계산하도록. */
  @jakarta.persistence.Transient private String loadedPhone;

  @jakarta.persistence.Transient private Boolean loadedDeleted;

  @jakarta.persistence.PostLoad
  @jakarta.persistence.PostPersist
  @jakarta.persistence.PostUpdate
  void rememberPhoneState() {
    this.loadedPhone = phone;
    this.loadedDeleted = deleted;
  }

  boolean phoneStateChanged() {
    return !java.util.Objects.equals(phone, loadedPhone)
        || !java.util.Objects.equals(deleted, loadedDeleted);
  }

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

  /** 이 회원(초대받은 친구)으로 인한 친구 초대 보상 지급 시각 — 1회 지급 표식 (ReferralRewardService). */
  @Column(name = "referral_rewarded_at")
  private LocalDateTime referralRewardedAt;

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

  // 쿠폰 만료·이벤트는 광고성 정보 — 광고성 수신 동의(notificationMarketing)가 있어야만 발송되며 기본 꺼짐
  @Column(name = "notification_coupon_expire")
  private Boolean notificationCouponExpire = false;

  @Column(name = "notification_event")
  private Boolean notificationEvent = false;

  @Column(name = "notification_announcement")
  private Boolean notificationAnnouncement = true;

  @Column(name = "notification_marketing")
  private Boolean notificationMarketing = false;

  /** 광고성 정보 수신 동의 시각. 철회 시 null. 정보통신망법 2년 주기 재확인 기준일. */
  @Column(name = "marketing_agreed_at")
  private LocalDateTime marketingAgreedAt;

  /** 광고성 수신 동의 2년 재확인 안내 발송 시각 (중복 발송 방지). */
  @Column(name = "marketing_reconfirm_notice_sent_at")
  private LocalDateTime marketingReconfirmNoticeSentAt;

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

  /** 탈퇴 후 복구 가능 기간. WithdrawalService.RECOVERY_DAYS 와 동일하게 유지. */
  public static final int RECOVERY_DAYS = 30;

  /**
   * 탈퇴 후 복구 기간이 지나 법정 보존(전자상거래법·전자금융거래법 5년) 목적으로만 남아 있는 회원인지. 이 회원의 계약·결제는 분리 보관 대상이라 관리자 일반 조회에서
   * 빠지고, 보존 기간이 끝나면 PrivacyPurgeService 가 파기한다.
   */
  public boolean isRetentionOnly() {
    return Boolean.TRUE.equals(deleted)
        && deletedAt != null
        && deletedAt.isBefore(LocalDateTime.now().minusDays(RECOVERY_DAYS));
  }
}
