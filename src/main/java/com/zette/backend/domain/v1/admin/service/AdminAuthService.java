package com.zette.backend.domain.v1.admin.service;

import com.zette.backend.domain.v1.admin.entity.AdminAccount;
import com.zette.backend.domain.v1.admin.entity.AdminRole;
import com.zette.backend.domain.v1.admin.repository.AdminAccountRepository;
import com.zette.backend.global.exception.CustomException;
import com.zette.backend.global.exception.ErrorCode;
import com.zette.backend.global.security.JwtTokenProvider;
import com.zette.backend.global.util.TotpService;
import io.jsonwebtoken.Claims;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 관리자 인증/계정 관리. 아이디·비밀번호(BCrypt) + 선택적 TOTP 2FA. */
@Service
@RequiredArgsConstructor
public class AdminAuthService {

  private final AdminAccountRepository repository;
  private final PasswordEncoder passwordEncoder;
  private final JwtTokenProvider jwtTokenProvider;
  private final TotpService totpService;

  @Value("${admin.totp.issuer:Zette Admin}")
  private String totpIssuer;

  /** 1차 로그인(아이디/비번). 2FA 켜져 있으면 OTP 챌린지 토큰만 발급. */
  @Transactional
  public LoginResult login(String username, String rawPassword) {
    AdminAccount admin =
        repository
            .findByUsername(username)
            .filter(AdminAccount::isEnabled)
            .orElseThrow(() -> new CustomException(ErrorCode.ADMIN_LOGIN_FAILED));
    if (!passwordEncoder.matches(rawPassword, admin.getPassword())) {
      throw new CustomException(ErrorCode.ADMIN_LOGIN_FAILED);
    }
    if (admin.isTotpEnabled()) {
      return LoginResult.mfa(jwtTokenProvider.createAdminMfaChallengeToken(admin.getId()));
    }
    admin.updateLastLogin(LocalDateTime.now());
    return LoginResult.success(issueAccess(admin), admin);
  }

  /** 2차(OTP) 검증 후 액세스 토큰 발급. */
  @Transactional
  public LoginResult verifyOtp(String challengeToken, String otp) {
    Claims claims;
    try {
      claims = jwtTokenProvider.getClaims(challengeToken);
    } catch (Exception e) {
      throw new CustomException(ErrorCode.ADMIN_LOGIN_FAILED);
    }
    if (!"MFA_CHALLENGE".equals(claims.get("type", String.class))) {
      throw new CustomException(ErrorCode.ADMIN_LOGIN_FAILED);
    }
    AdminAccount admin =
        repository
            .findById(Long.parseLong(claims.getSubject()))
            .filter(AdminAccount::isEnabled)
            .orElseThrow(() -> new CustomException(ErrorCode.ADMIN_LOGIN_FAILED));
    if (!admin.isTotpEnabled() || !totpService.verify(admin.getTotpSecret(), otp)) {
      throw new CustomException(ErrorCode.ADMIN_OTP_INVALID);
    }
    admin.updateLastLogin(LocalDateTime.now());
    return LoginResult.success(issueAccess(admin), admin);
  }

  // ── 2FA 설정 ──────────────────────────────────────────────────────────────

  @Transactional
  public TotpSetup setupTotp(Long adminId) {
    AdminAccount admin = get(adminId);
    String secret = totpService.generateSecret();
    admin.prepareTotp(secret);
    return new TotpSetup(
        secret, totpService.buildOtpAuthUrl(totpIssuer, admin.getUsername(), secret));
  }

  @Transactional
  public void enableTotp(Long adminId, String otp) {
    AdminAccount admin = get(adminId);
    if (admin.getTotpSecret() == null) {
      throw new CustomException(ErrorCode.ADMIN_2FA_NOT_READY);
    }
    if (!totpService.verify(admin.getTotpSecret(), otp)) {
      throw new CustomException(ErrorCode.ADMIN_OTP_INVALID);
    }
    admin.enableTotp();
  }

  @Transactional
  public void disableTotp(Long adminId, String currentPassword) {
    AdminAccount admin = get(adminId);
    if (!passwordEncoder.matches(currentPassword, admin.getPassword())) {
      throw new CustomException(ErrorCode.ADMIN_LOGIN_FAILED);
    }
    admin.disableTotp();
  }

  @Transactional
  public void changePassword(Long adminId, String currentPassword, String newPassword) {
    AdminAccount admin = get(adminId);
    if (!passwordEncoder.matches(currentPassword, admin.getPassword())) {
      throw new CustomException(ErrorCode.ADMIN_LOGIN_FAILED);
    }
    admin.changePassword(passwordEncoder.encode(newPassword));
  }

  // ── 계정 관리 (SUPER_ADMIN) ────────────────────────────────────────────────

  @Transactional
  public AdminAccount createAdmin(
      String username, String rawPassword, String name, AdminRole role) {
    if (repository.existsByUsername(username)) {
      throw new CustomException(ErrorCode.ADMIN_USERNAME_TAKEN);
    }
    return repository.save(
        AdminAccount.builder()
            .username(username)
            .password(passwordEncoder.encode(rawPassword))
            .name(name)
            .role(role)
            .build());
  }

  public List<AdminAccount> listAdmins() {
    return repository.findAll();
  }

  @Transactional
  public void updateRole(Long adminId, AdminRole role) {
    get(adminId).updateRole(role);
  }

  @Transactional
  public void setEnabled(Long adminId, boolean enabled) {
    get(adminId).setEnabled(enabled);
  }

  @Transactional
  public void resetPassword(Long adminId, String newPassword) {
    get(adminId).changePassword(passwordEncoder.encode(newPassword));
  }

  public AdminAccount get(Long adminId) {
    return repository
        .findById(adminId)
        .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));
  }

  private String issueAccess(AdminAccount admin) {
    return jwtTokenProvider.createAdminAccessToken(
        admin.getId(), admin.getUsername(), admin.getRole().name());
  }

  /** 로그인 결과: 2FA 필요 시 mfaToken, 아니면 accessToken+admin. */
  public record LoginResult(
      boolean mfaRequired, String mfaToken, String accessToken, AdminAccount admin) {
    static LoginResult mfa(String token) {
      return new LoginResult(true, token, null, null);
    }

    static LoginResult success(String accessToken, AdminAccount admin) {
      return new LoginResult(false, null, accessToken, admin);
    }
  }

  public record TotpSetup(String secret, String otpAuthUrl) {}
}
