package com.easyrent.backend.domain.v1.user.entity;

import com.easyrent.backend.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(
    name = "withdrawal_logs",
    indexes = {
      @Index(name = "idx_withdrawal_logs_phone", columnList = "phone"),
      @Index(name = "idx_withdrawal_logs_phone_hmac", columnList = "phone_hmac")
    })
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class WithdrawalLog extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @Column(length = 500)
  private String reason;

  @Column(length = 20, name = "phone")
  private String phone;

  /**
   * 원본 전화번호의 비가역 HMAC. 원본 phone 파기(null 처리) 후에도 다른 소셜 계정 재가입 탐지에 사용한다. 파기 대상 아님(PII 아님). 기존 행에는 값이
   * 없을 수 있어 nullable 이며, 스케줄러가 익명화 직전에 backfill 한다.
   */
  @Column(length = 128, name = "phone_hmac")
  private String phoneHmac;

  @Column(length = 100, name = "email")
  private String email;

  @Column(length = 50, name = "name")
  private String name;

  @Column(name = "point_balance")
  private Integer pointBalance;

  @Builder
  public WithdrawalLog(
      User user,
      String reason,
      String phone,
      String phoneHmac,
      String email,
      String name,
      Integer pointBalance) {
    this.user = user;
    this.reason = reason;
    this.phone = phone;
    this.phoneHmac = phoneHmac;
    this.email = email;
    this.name = name;
    this.pointBalance = pointBalance;
  }

  /** phone_hmac 이 비어있는 과거 행을 backfill 할 때만 사용한다. 이미 값이 있으면 덮어쓰지 않는다. */
  public void backfillPhoneHmac(String phoneHmac) {
    if (this.phoneHmac == null) {
      this.phoneHmac = phoneHmac;
    }
  }
}
