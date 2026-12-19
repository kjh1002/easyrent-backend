package com.easyrent.backend.domain.v1.admin.service;

import com.easyrent.backend.domain.v1.admin.entity.AdminAccount;
import com.easyrent.backend.domain.v1.admin.entity.AdminLog;
import com.easyrent.backend.domain.v1.admin.entity.AdminRole;
import com.easyrent.backend.domain.v1.admin.repository.AdminAccountRepository;
import com.easyrent.backend.global.alert.AlertLevel;
import com.easyrent.backend.global.alert.AlertNotifier;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.logging.RequestLoggingFilter;
import com.easyrent.backend.global.logging.SecurityAuditLogger;
import com.easyrent.backend.global.security.JwtTokenProvider;
import com.easyrent.backend.global.util.TotpService;
import io.jsonwebtoken.Claims;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.List;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.slf4j.MDC;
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
  private static final String IP_FAIL_PREFIX = "admin:login:fail:ip:";
  private static final int MAX_IP_ATTEMPTS = 10;

  private final AdminAccountRepository repository;
  private final PasswordEncoder passwordEncoder;
  private final JwtTokenProvider jwtTokenProvider;
  private final TotpService totpService;
  private final RedisTemplate<String, String> redisTemplate;
  private final SecurityAuditLogger securityAuditLogger;
  private final AlertNotifier alertNotifier;
  private final AdminLogService adminLogService;

  @Value("${admin.totp.issuer:Easyrent Admin}")
  private String totpIssuer;

  /** 1차 로그인(아이디/비번). 2FA 켜져 있으면 OTP 챌린지 토큰만 발급. */
  @Transactional(noRollbackFor = CustomException.class)
  public LoginResult login(String username, String rawPassword) {
    assertIpNotBlocked();
    AdminAccount account = repository.findByUsername(username).orElse(null);
    String failKey = LOGIN_FAIL_PREFIX + (account != null ? account.getUsername() : username);
    assertNotLocked(username, failKey, account);
    AdminAccount admin = account != null && account.isEnabled() ? account : null;
    if (admin == null || !passwordEncoder.matches(rawPassword, admin.getPassword())) {
      // 비밀번호 원문은 절대 남기지 않는다 — 아이디/결과만.
      securityAuditLogger.event(
          "admin_login_password_failed",
          username,
          "ADMIN_ACCOUNT",
          admin != null ? admin.getId() : null,
          SecurityAuditLogger.RESULT_FAILURE);
      logLoginFailure(account, account != null && !account.isEnabled() ? "비활성 계정" : "비밀번호 불일치");
      recordLoginFailure(username, failKey);
      throw new CustomException(ErrorCode.ADMIN_LOGIN_FAILED);
    }
    if (admin.isTotpEnabled()) {
      securityAuditLogger.event(
          "admin_login_password_ok",
          username,
          "ADMIN_ACCOUNT",
          admin.getId(),
          SecurityAuditLogger.RESULT_SUCCESS,
          java.util.Map.of("next", "MFA_CHALLENGE"));
      return LoginResult.mfa(jwtTokenProvider.createAdminMfaChallengeToken(admin.getId()));
    }
    redisTemplate.delete(failKey);
    // 2FA 미설정 → 첫 로그인 2FA 강제 등록. access 토큰 대신 셋업 토큰 반환(보호자원 접근 불가).
    securityAuditLogger.event(
        "admin_login_password_ok",
        username,
        "ADMIN_ACCOUNT",
        admin.getId(),
        SecurityAuditLogger.RESULT_SUCCESS,
        java.util.Map.of("next", "MFA_SETUP"));
    return LoginResult.setup(jwtTokenProvider.createAdminMfaSetupToken(admin.getId()));
  }

  /** 무차별 대입 방어: 실패 {@value #MAX_LOGIN_ATTEMPTS}회 도달 시 {@value #LOCKOUT_SECONDS}초 잠금. */
  private void assertNotLocked(String username, String failKey, AdminAccount account) {
    String count = redisTemplate.opsForValue().get(failKey);
    if (count != null && Integer.parseInt(count) >= MAX_LOGIN_ATTEMPTS) {
      logLoginFailure(account, "계정 잠금");
      securityAuditLogger.event(
          "admin_login_locked",
          username,
          "ADMIN_ACCOUNT",
          null,
          SecurityAuditLogger.RESULT_BLOCKED,
          java.util.Map.of("attempts", count));
      recordIpFailure();
      throw new CustomException(ErrorCode.ADMIN_LOGIN_LOCKED);
    }
  }

  private void assertIpNotBlocked() {
    String ip = MDC.get(RequestLoggingFilter.MDC_CLIENT_IP);
    String count = ip == null ? null : redisTemplate.opsForValue().get(IP_FAIL_PREFIX + ip);
    if (count != null && Integer.parseInt(count) >= MAX_IP_ATTEMPTS) {
      throw new CustomException(ErrorCode.ADMIN_LOGIN_LOCKED);
    }
  }

  private void recordIpFailure() {
    String ip = MDC.get(RequestLoggingFilter.MDC_CLIENT_IP);
    if (ip == null) {
      return;
    }
    String key = IP_FAIL_PREFIX + ip;
    Long attempts = redisTemplate.opsForValue().increment(key);
    if (attempts == null || (attempts != 1L && attempts != MAX_IP_ATTEMPTS)) {
      return;
    }
    redisTemplate.expire(key, LOCKOUT_SECONDS, TimeUnit.SECONDS);
    if (attempts == MAX_IP_ATTEMPTS) {
      securityAuditLogger.event(
          "admin_login_ip_blocked",
          ip,
          "CLIENT_IP",
          null,
          SecurityAuditLogger.RESULT_BLOCKED,
          java.util.Map.of("attempts", String.valueOf(attempts)));
      try {
        alertNotifier.send(
            AlertLevel.SECURITY,
            "관리자 로그인 IP 차단",
            "같은 IP에서 관리자 로그인 실패가 "
                + attempts
                + "회 발생해 해당 IP의 관리자 로그인을 "
                + (LOCKOUT_SECONDS / 60)
                + "분간 차단했습니다.",
            java.util.Map.of("실패횟수", String.valueOf(attempts)),
            "admin-ip-block:" + ip);
      } catch (Exception ignored) {
      }
    }
  }

  private void recordLoginFailure(String username, String failKey) {
    recordIpFailure();
    Long attempts = redisTemplate.opsForValue().increment(failKey);
    if (attempts != null && attempts == 1L) {
      redisTemplate.expire(failKey, LOCKOUT_SECONDS, TimeUnit.SECONDS);
    }
    if (attempts != null && attempts >= MAX_LOGIN_ATTEMPTS) {
      securityAuditLogger.event(
          "admin_login_locked",
          username,
          "ADMIN_ACCOUNT",
          null,
          SecurityAuditLogger.RESULT_BLOCKED,
          java.util.Map.of("attempts", String.valueOf(attempts)));
      notifyLockout(username, attempts);
      throw new CustomException(ErrorCode.ADMIN_LOGIN_LOCKED);
    }
  }

  /**
   * 관리자 계정 잠금(무차별 대입 의심) 알림.
   *
   * <p>비밀번호·시도값은 절대 싣지 않는다 — 관리자 아이디와 시도 횟수만 보낸다. 아이디는 이미 감사 로그에 남는 식별자이고, 공격 대상 계정을 알아야 대응이 가능하다.
   */
  private void notifyLockout(String username, long attempts) {
    try {
      alertNotifier.send(
          AlertLevel.SECURITY,
          "관리자 로그인 실패 급증",
          "관리자 계정이 연속 실패 "
              + attempts
              + "회로 잠겼습니다(잠금 "
              + (LOCKOUT_SECONDS / 60)
              + "분). 무차별 대입 시도일 수 있습니다.",
          java.util.Map.of("관리자", username, "실패횟수", String.valueOf(attempts)),
          "admin-lockout:" + username);
    } catch (Exception ignored) {
      // 알림 실패가 로그인 흐름을 바꾸면 안 된다.
    }
  }

  /** 2차(OTP) 검증 후 액세스 토큰 발급. */
  @Transactional(noRollbackFor = CustomException.class)
  public LoginResult verifyOtp(String challengeToken, String otp) {
    assertIpNotBlocked();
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
    String failKey = LOGIN_FAIL_PREFIX + admin.getUsername();
    assertNotLocked(admin.getUsername(), failKey, admin);
    if (!admin.isTotpEnabled() || !totpService.verify(admin.getTotpSecret(), otp)) {
      // OTP 값 자체는 절대 남기지 않는다.
      securityAuditLogger.event(
          "admin_otp_failed",
          admin.getUsername(),
          "ADMIN_ACCOUNT",
          admin.getId(),
          SecurityAuditLogger.RESULT_FAILURE);
      logLoginFailure(admin, "OTP 불일치");
      recordLoginFailure(admin.getUsername(), failKey);
      throw new CustomException(ErrorCode.ADMIN_OTP_INVALID);
    }
    redisTemplate.delete(failKey);
    admin.updateLastLogin(LocalDateTime.now());
    securityAuditLogger.event(
        "admin_login_success",
        admin.getUsername(),
        "ADMIN_ACCOUNT",
        admin.getId(),
        SecurityAuditLogger.RESULT_SUCCESS,
        java.util.Map.of("role", admin.getRole() == null ? "-" : admin.getRole().name()));
    logLogin(admin);
    return LoginResult.success(issueAccess(admin, new Date()), admin);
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
    securityAuditLogger.event(
        "admin_2fa_enabled",
        admin.getUsername(),
        "ADMIN_ACCOUNT",
        adminId,
        SecurityAuditLogger.RESULT_SUCCESS);
  }

  @Transactional
  public void disableTotp(Long adminId, String currentPassword) {
    AdminAccount admin = get(adminId);
    if (!passwordEncoder.matches(currentPassword, admin.getPassword())) {
      securityAuditLogger.event(
          "admin_2fa_disable_denied",
          admin.getUsername(),
          "ADMIN_ACCOUNT",
          adminId,
          SecurityAuditLogger.RESULT_FAILURE);
      throw new CustomException(ErrorCode.ADMIN_LOGIN_FAILED);
    }
    admin.disableTotp();
    securityAuditLogger.event(
        "admin_2fa_disabled",
        admin.getUsername(),
        "ADMIN_ACCOUNT",
        adminId,
        SecurityAuditLogger.RESULT_SUCCESS);
  }

  @Transactional
  public void changePassword(Long adminId, String currentPassword, String newPassword) {
    AdminAccount admin = get(adminId);
    if (!passwordEncoder.matches(currentPassword, admin.getPassword())) {
      securityAuditLogger.event(
          "admin_password_change_denied",
          admin.getUsername(),
          "ADMIN_ACCOUNT",
          adminId,
          SecurityAuditLogger.RESULT_FAILURE);
      throw new CustomException(ErrorCode.ADMIN_LOGIN_FAILED);
    }
    admin.changePassword(passwordEncoder.encode(newPassword));
    securityAuditLogger.event(
        "admin_password_changed",
        admin.getUsername(),
        "ADMIN_ACCOUNT",
        adminId,
        SecurityAuditLogger.RESULT_SUCCESS);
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
    securityAuditLogger.event(
        "admin_login_success",
        admin.getUsername(),
        "ADMIN_ACCOUNT",
        admin.getId(),
        SecurityAuditLogger.RESULT_SUCCESS,
        java.util.Map.of("via", "FIRST_2FA_SETUP"));
    logLogin(admin);
    return LoginResult.success(issueAccess(admin, new Date()), admin);
  }

  /** 접속기록(DB) — security.jsonl 은 보관 기간이 짧아, 1년 이상 보관 대상인 접속기록은 admin_logs 에도 남긴다. */
  private void logLogin(AdminAccount admin) {
    adminLogService.logAs(
        admin.getId(),
        AdminLog.ActionType.ADMIN_LOGIN,
        "ADMIN_ACCOUNT",
        admin.getId(),
        "관리자 로그인: " + admin.getUsername(),
        null);
  }

  private void logLoginFailure(AdminAccount account, String reason) {
    if (account == null) {
      return;
    }
    adminLogService.logAs(
        account.getId(),
        AdminLog.ActionType.ADMIN_LOGIN_FAIL,
        "ADMIN_ACCOUNT",
        account.getId(),
        "관리자 로그인 실패(" + reason + "): " + account.getUsername(),
        null);
  }

  public void logLogout(Long adminId, String username) {
    adminLogService.logAs(
        adminId,
        AdminLog.ActionType.ADMIN_LOGOUT,
        "ADMIN_ACCOUNT",
        adminId,
        "관리자 로그아웃: " + username,
        null);
  }

  /** 권한 부여·변경·말소 기록(DB, 3년 이상 보관 대상). 행위자는 현재 로그인한 최고 관리자. */
  private void logAccountChange(String actionType, Long targetAdminId, String description) {
    adminLogService.log(actionType, "ADMIN_ACCOUNT", targetAdminId, description, (Object) null);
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
    AdminAccount created =
        repository.save(
            AdminAccount.builder()
                .username(username)
                .password(passwordEncoder.encode(rawPassword))
                .name(name)
                .role(role)
                .build());
    securityAuditLogger.event(
        "admin_account_created",
        null,
        "ADMIN_ACCOUNT",
        created.getId(),
        SecurityAuditLogger.RESULT_SUCCESS,
        java.util.Map.of("newUsername", username, "role", role == null ? "-" : role.name()));
    logAccountChange(
        AdminLog.ActionType.ADMIN_ACCOUNT_CREATE,
        created.getId(),
        "관리자 계정 생성: " + username + " (" + role + ")");
    return created;
  }

  public List<AdminAccount> listAdmins() {
    return repository.findAll();
  }

  @Transactional
  public void assignComplex(Long adminId, Long complexId) {
    get(adminId).assignComplex(complexId);
    logAccountChange(
        AdminLog.ActionType.COMPLEX_CHANGE,
        adminId,
        "관리자 담당 단지 변경: " + (complexId == null ? "없음" : "단지 " + complexId));
  }

  @Transactional
  public void updateRole(Long adminId, AdminRole role) {
    get(adminId).updateRole(role);
    securityAuditLogger.event(
        "admin_role_changed",
        null,
        "ADMIN_ACCOUNT",
        adminId,
        SecurityAuditLogger.RESULT_SUCCESS,
        java.util.Map.of("newRole", role == null ? "-" : role.name()));
    logAccountChange(AdminLog.ActionType.ADMIN_ROLE_CHANGE, adminId, "관리자 권한 변경: " + role);
  }

  @Transactional
  public void setEnabled(Long adminId, boolean enabled) {
    get(adminId).setEnabled(enabled);
    securityAuditLogger.event(
        "admin_account_enabled_changed",
        null,
        "ADMIN_ACCOUNT",
        adminId,
        SecurityAuditLogger.RESULT_SUCCESS,
        java.util.Map.of("enabled", String.valueOf(enabled)));
    logAccountChange(
        AdminLog.ActionType.ADMIN_ENABLED_CHANGE,
        adminId,
        enabled ? "관리자 계정 활성화" : "관리자 계정 비활성화(권한 말소)");
  }

  @Transactional
  public void resetPassword(Long adminId, String newPassword) {
    get(adminId).changePassword(passwordEncoder.encode(newPassword));
    securityAuditLogger.event(
        "admin_password_reset", null, "ADMIN_ACCOUNT", adminId, SecurityAuditLogger.RESULT_SUCCESS);
    logAccountChange(AdminLog.ActionType.ADMIN_PASSWORD_RESET, adminId, "관리자 비밀번호 초기화");
  }

  /** 세션 연장 — 비활성화된 계정은 거절하고, 현재 역할로 1시간짜리 토큰을 새로 발급한다. */
  @Transactional(readOnly = true)
  public String extendSession(Long adminId, Instant loginAt) {
    if (loginAt == null
        || !Instant.now().isBefore(loginAt.plusMillis(JwtTokenProvider.ADMIN_SESSION_MAX_MS))) {
      throw new CustomException(ErrorCode.ADMIN_SESSION_LIMIT);
    }
    AdminAccount admin =
        repository
            .findById(adminId)
            .filter(AdminAccount::isEnabled)
            .orElseThrow(() -> new CustomException(ErrorCode.ADMIN_LOGIN_FAILED));
    securityAuditLogger.event(
        "admin_session_extended",
        admin.getUsername(),
        "ADMIN_ACCOUNT",
        admin.getId(),
        SecurityAuditLogger.RESULT_SUCCESS);
    return issueAccess(admin, Date.from(loginAt));
  }

  public AdminAccount get(Long adminId) {
    return repository
        .findById(adminId)
        .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));
  }

  private String issueAccess(AdminAccount admin, Date loginAt) {
    return jwtTokenProvider.createAdminAccessToken(
        admin.getId(), admin.getUsername(), admin.getRole().name(), loginAt);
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
