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
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 관리자 인증/계정 관리. 아이디·비밀번호(BCrypt) + 선택적 TOTP 2FA. */
@Service
@RequiredArgsConstructor
public class AdminAuthService {

  private static final String LOGIN_FAIL_PREFIX = "admin:login:fail:";
  private static final int MAX_LOGIN_ATTEMPTS = 5;
  private static final int LOCKOUT_SECONDS = 900;

  private final AdminAccountRepository repository;
  private final PasswordEncoder passwordEncoder;
  private final JwtTokenProvider jwtTokenProvider;
  private final TotpService totpService;
  private final RedisTemplate<String, String> redisTemplate;

  @Value("${admin.totp.issuer:Zette Admin}")
  private String totpIssuer;

  /** 1차 로그인(아이디/비번). 2FA 켜져 있으면 OTP 챌린지 토큰만 발급. */
  @Transactional
  public LoginResult login(String username, String rawPassword) {
    String failKey = LOGIN_FAIL_PREFIX + username;
    assertNotLocked(failKey);
    AdminAccount admin =
        repository.findByUsername(username).filter(AdminAccount::isEnabled).orElse(null);
    if (admin == null || !passwordEncoder.matches(rawPassword, admin.getPassword())) {
      recordLoginFailure(failKey);
      throw new CustomException(ErrorCode.ADMIN_LOGIN_FAILED);
    }
    // 로그인 성공 → 실패 카운터 초기화
    redisTemplate.delete(failKey);
    if (admin.isTotpEnabled()) {
      return LoginResult.mfa(jwtTokenProvider.createAdminMfaChallengeToken(admin.getId()));
    }
    // 2FA 미설정 → 첫 로그인 2FA 강제 등록. access 토큰 대신 셋업 토큰 반환(보호자원 접근 불가).
    return LoginResult.setup(jwtTokenProvider.createAdminMfaSetupToken(admin.getId()));
  }

  /** 무차별 대입 방어: 실패 {@value #MAX_LOGIN_ATTEMPTS}회 도달 시 {@value #LOCKOUT_SECONDS}초 잠금. */
  private void assertNotLocked(String failKey) {
    String count = redisTemplate.opsForValue().get(failKey);
    if (count != null && Integer.parseInt(count) >= MAX_LOGIN_ATTEMPTS) {
      throw new CustomException(ErrorCode.ADMIN_LOGIN_LOCKED);
    }
  }

  private void recordLoginFailure(String failKey) {
    Long attempts = redisTemplate.opsForValue().increment(failKey);
    if (attempts != null && attempts == 1L) {
      redisTemplate.expire(failKey, LOCKOUT_SECONDS, TimeUnit.SECONDS);
    }
    if (attempts != null && attempts >= MAX_LOGIN_ATTEMPTS) {
      throw new CustomException(ErrorCode.ADMIN_LOGIN_LOCKED);
    }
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

  // ── 첫 로그인 2FA 강제 등록 (셋업 토큰 기반, 미인증 상태에서 호출) ──────────────

  /** 셋업 토큰 검증 후 시크릿 발급(인증앱 등록용). */
  @Transactional
  public TotpSetup setupTotpFirst(String setupToken) {
    return setupTotp(parseSetupToken(setupToken));
  }

  /** 셋업 토큰 + OTP 검증 → 2FA 활성화 후 access 토큰 발급(로그인 완료). */
  @Transactional
  public LoginResult enableTotpFirst(String setupToken, String otp) {
    Long adminId = parseSetupToken(setupToken);
    enableTotp(adminId, otp);
    AdminAccount admin = get(adminId);
    admin.updateLastLogin(LocalDateTime.now());
    return LoginResult.success(issueAccess(admin), admin);
  }

  private Long parseSetupToken(String setupToken) {
    Claims claims;
    try {
      claims = jwtTokenProvider.getClaims(setupToken);
    } catch (Exception e) {
      throw new CustomException(ErrorCode.ADMIN_LOGIN_FAILED);
    }
    if (!"MFA_SETUP".equals(claims.get("type", String.class))) {
      throw new CustomException(ErrorCode.ADMIN_LOGIN_FAILED);
    }
    return Long.parseLong(claims.getSubject());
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

  /**
   * 로그인 결과. - mfaRequired: 2FA 설정된 계정 → OTP 입력 필요(mfaToken) - setupRequired: 2FA 미설정(첫 로그인) → 2FA
   * 등록 강제(setupToken) - 둘 다 아니면 accessToken+admin (로그인 완료)
   */
  public record LoginResult(
      boolean mfaRequired,
      boolean setupRequired,
      String mfaToken,
      String setupToken,
      String accessToken,
      AdminAccount admin) {
    static LoginResult mfa(String token) {
      return new LoginResult(true, false, token, null, null, null);
    }

    static LoginResult setup(String token) {
      return new LoginResult(false, true, null, token, null, null);
    }

    static LoginResult success(String accessToken, AdminAccount admin) {
      return new LoginResult(false, false, null, null, accessToken, admin);
    }
  }

  public record TotpSetup(String secret, String otpAuthUrl) {}
}
