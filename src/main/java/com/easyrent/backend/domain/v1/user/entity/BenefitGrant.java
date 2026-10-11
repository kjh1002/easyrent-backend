package com.easyrent.backend.domain.v1.user.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 혜택 지급 이력 — 휴대폰 HMAC 당 혜택 종류별 1회. 번호를 바꾼 뒤 옛 번호로 새 계정을 만들어 혜택을 다시 받는 것과 동시 요청 중복 지급을 막는다.
 *
 * <p>원본 번호는 저장하지 않는다(HMAC 만). 지급일로부터 1년 후 파기(PrivacyPurgeScheduler) — 개인정보 처리방침에 고지.
 */
@Entity
@Table(
    name = "benefit_grants",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uk_benefit_grants_phone_type",
            columnNames = {"phone_hmac", "benefit_type"}))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BenefitGrant {

  public enum BenefitType {
    /** 신규 가입 혜택 (가입 포인트 + 첫 결제 쿠폰) */
    SIGNUP,
    /** 친구 초대 보상 — 초대받은 친구의 번호 기준 */
    REFERRAL
  }

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(name = "phone_hmac", nullable = false, length = 64)
  private String phoneHmac;

  @Enumerated(EnumType.STRING)
  @Column(name = "benefit_type", nullable = false, length = 20)
  private BenefitType benefitType;

  @Column(name = "user_id", nullable = false)
  private Long userId;

  @Column(name = "granted_at", nullable = false)
  private LocalDateTime grantedAt;

  public BenefitGrant(String phoneHmac, BenefitType benefitType, Long userId) {
    this(phoneHmac, benefitType, userId, LocalDateTime.now());
  }

  /** 과거 지급분 이관용 — 보관기간(1년)이 실제 지급일 기준이 되도록 지급 시각을 지정한다. */
  public BenefitGrant(
      String phoneHmac, BenefitType benefitType, Long userId, LocalDateTime grantedAt) {
    this.phoneHmac = phoneHmac;
    this.benefitType = benefitType;
    this.userId = userId;
    this.grantedAt = grantedAt != null ? grantedAt : LocalDateTime.now();
  }
}
