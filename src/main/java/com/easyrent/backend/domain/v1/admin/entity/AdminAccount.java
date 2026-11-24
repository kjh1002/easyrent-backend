package com.easyrent.backend.domain.v1.admin.entity;

import com.easyrent.backend.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 관리자 계정 — 앱 사용자(User)와 분리된 별도 인증 주체. 아이디/비밀번호(BCrypt)로 서버측 인증하며, 선택적으로 TOTP 2FA 를 건다. 소셜 로그인을 거치지
 * 않는다.
 */
@Entity
@Table(name = "admin_account")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AdminAccount extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, unique = true, length = 50)
  private String username;

  /** BCrypt 해시 */
  @Column(nullable = false, length = 100)
  private String password;

  @Column(nullable = false, length = 50)
  private String name;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private AdminRole role;

  /** TOTP base32 시크릿. 2FA 설정 전엔 null, 설정 중엔 pending(enabled=false). */
  @Column(name = "totp_secret", length = 64)
  private String totpSecret;

  @Column(name = "totp_enabled", nullable = false)
  private boolean totpEnabled = false;

  @Column(nullable = false)
  private boolean enabled = true;

  @Column(name = "last_login_at")
  private LocalDateTime lastLoginAt;

  @Column(name = "complex_id")
  private Long complexId;

  public void assignComplex(Long complexId) {
    this.complexId = complexId;
  }

  @Builder
  public AdminAccount(String username, String password, String name, AdminRole role) {
    this.username = username;
    this.password = password;
    this.name = name;
    this.role = role;
    this.enabled = true;
    this.totpEnabled = false;
  }

  public void changePassword(String encodedPassword) {
    this.password = encodedPassword;
  }

  public void updateRole(AdminRole role) {
    this.role = role;
  }

  public void setEnabled(boolean enabled) {
    this.enabled = enabled;
  }

  public void updateLastLogin(LocalDateTime at) {
    this.lastLoginAt = at;
  }

  /** 2FA 설정 시작: 시크릿 저장(아직 미활성). */
  public void prepareTotp(String secret) {
    this.totpSecret = secret;
    this.totpEnabled = false;
  }

  /** 2FA 활성화(검증 성공 후). */
  public void enableTotp() {
    this.totpEnabled = true;
  }

  /** 2FA 해제. */
  public void disableTotp() {
    this.totpSecret = null;
    this.totpEnabled = false;
  }
}
