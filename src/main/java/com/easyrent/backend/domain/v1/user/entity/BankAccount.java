package com.easyrent.backend.domain.v1.user.entity;

import com.easyrent.backend.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 사용자 계좌정보 (암호화 저장).
 *
 * <p>계좌번호는 encryptedAccountNumber에 암호화되어 저장. keyVersion으로 키 로테이션 추적.
 */
@Entity
@Table(name = "bank_accounts")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class BankAccount extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  /** 은행코드 (예: 004, 088) */
  @Column(nullable = false, length = 10, name = "bank_code")
  private String bankCode;

  /** 은행명 */
  @Column(length = 50, name = "bank_name")
  private String bankName;

  /** 암호화된 계좌번호 */
  @Column(nullable = false, length = 500, name = "encrypted_account_number")
  private String encryptedAccountNumber;

  /** 예금주명 */
  @Column(nullable = false, length = 50, name = "account_holder")
  private String accountHolder;

  /** 암호화 키 버전 (로테이션 추적) */
  @Column(nullable = false, name = "key_version")
  private Integer keyVersion = 1;

  /** 기본 계좌 여부 */
  @Column(nullable = false, name = "is_default")
  private Boolean isDefault = false;

  @Column(nullable = false)
  private Boolean deleted = false;

  @Builder
  public BankAccount(
      User user,
      String bankCode,
      String bankName,
      String encryptedAccountNumber,
      String accountHolder,
      Integer keyVersion,
      Boolean isDefault) {
    this.user = user;
    this.bankCode = bankCode;
    this.bankName = bankName;
    this.encryptedAccountNumber = encryptedAccountNumber;
    this.accountHolder = accountHolder;
    this.keyVersion = keyVersion != null ? keyVersion : 1;
    this.isDefault = isDefault != null ? isDefault : false;
  }
}
