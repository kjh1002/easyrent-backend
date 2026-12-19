package com.easyrent.backend.domain.v1.admin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.admin.entity.AdminAccount;
import com.easyrent.backend.domain.v1.admin.entity.AdminLog;
import com.easyrent.backend.domain.v1.admin.entity.AdminRole;
import com.easyrent.backend.domain.v1.admin.repository.AdminAccountRepository;
import com.easyrent.backend.global.alert.AlertLevel;
import com.easyrent.backend.global.alert.AlertNotifier;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.logging.SecurityAuditLogger;
import com.easyrent.backend.global.security.JwtTokenProvider;
import com.easyrent.backend.global.util.TotpService;
import io.jsonwebtoken.Claims;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

@Tag("unit")
class AdminAuthHardeningTest {

  private static final String FAIL_KEY = "admin:login:fail:op";
  private static final long HOUR_MS = 3600_000L;

  private final AdminAccountRepository repository = mock(AdminAccountRepository.class);
  private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
  private final JwtTokenProvider jwt =
      new JwtTokenProvider("test-secret-key-for-admin-auth-hardening-0123456789", HOUR_MS, 1);
  private final TotpService totp = mock(TotpService.class);

  @SuppressWarnings("unchecked")
  private final RedisTemplate<String, String> redis = mock(RedisTemplate.class);

  @SuppressWarnings("unchecked")
  private final ValueOperations<String, String> values = mock(ValueOperations.class);

  private final AlertNotifier alerts = mock(AlertNotifier.class);
  private final AdminLogService adminLogs = mock(AdminLogService.class);
  private final AdminAuthService service =
      new AdminAuthService(
          repository,
          passwordEncoder,
          jwt,
          totp,
          redis,
          mock(SecurityAuditLogger.class),
          alerts,
          adminLogs);

  private AdminAccount admin() {
    AdminAccount admin =
        AdminAccount.builder().username("op").password("hash").role(AdminRole.OPERATOR).build();
    ReflectionTestUtils.setField(admin, "id", 7L);
    admin.prepareTotp("secret");
    admin.enableTotp();
    when(repository.findByUsername("op")).thenReturn(Optional.of(admin));
    when(repository.findById(7L)).thenReturn(Optional.of(admin));
    when(redis.opsForValue()).thenReturn(values);
    return admin;
  }

  @Test
  @DisplayName("OTP 실패는 잠금 카운터에 쌓이고 5회째에 잠금·알림 — 접속기록에도 남는다")
  void otpFailuresLockOut() {
    admin();
    String challenge = jwt.createAdminMfaChallengeToken(7L);
    when(totp.verify("secret", "000000")).thenReturn(false);

    when(values.increment(FAIL_KEY)).thenReturn(4L);
    assertThatThrownBy(() -> service.verifyOtp(challenge, "000000"))
        .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ADMIN_OTP_INVALID);
    verify(alerts, never()).send(any(), anyString(), anyString(), any(), anyString());

    when(values.increment(FAIL_KEY)).thenReturn(5L);
    assertThatThrownBy(() -> service.verifyOtp(challenge, "000000"))
        .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ADMIN_LOGIN_LOCKED);
    verify(alerts).send(eq(AlertLevel.SECURITY), anyString(), anyString(), any(), anyString());
    verify(adminLogs, times(2))
        .logAs(
            eq(7L),
            eq(AdminLog.ActionType.ADMIN_LOGIN_FAIL),
            eq("ADMIN_ACCOUNT"),
            eq(7L),
            anyString(),
            any());
  }

  @Test
  @DisplayName("잠긴 계정은 올바른 OTP 도 거절하고, 비밀번호만 맞아서는 실패 횟수가 초기화되지 않는다")
  void lockBlocksOtpAndPasswordDoesNotReset() {
    admin();
    when(passwordEncoder.matches("pw", "hash")).thenReturn(true);
    when(values.get(FAIL_KEY)).thenReturn("4");
    assertThat(service.login("op", "pw").mfaRequired()).isTrue();
    verify(redis, never()).delete(FAIL_KEY);

    when(values.get(FAIL_KEY)).thenReturn("5");
    when(totp.verify("secret", "123456")).thenReturn(true);
    String challenge = jwt.createAdminMfaChallengeToken(7L);
    assertThatThrownBy(() -> service.verifyOtp(challenge, "123456"))
        .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ADMIN_LOGIN_LOCKED);

    when(values.get(FAIL_KEY)).thenReturn("4");
    assertThat(service.verifyOtp(challenge, "123456").accessToken()).isNotNull();
    verify(redis).delete(FAIL_KEY);
  }

  @Test
  @DisplayName("아이디 대소문자를 바꿔도 같은 계정의 잠금 카운터에 쌓인다")
  void usernameCaseVariantsShareOneLockCounter() {
    AdminAccount admin = admin();
    when(repository.findByUsername("OP")).thenReturn(Optional.of(admin));
    assertThatThrownBy(() -> service.login("OP", "wrong"))
        .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ADMIN_LOGIN_FAILED);
    verify(values).increment(FAIL_KEY);

    when(values.get(FAIL_KEY)).thenReturn("5");
    assertThatThrownBy(() -> service.login("OP", "wrong"))
        .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ADMIN_LOGIN_LOCKED);
  }

  @Test
  @DisplayName("같은 IP 의 실패가 10회 쌓이면 알림을 보내고, 그 IP 는 올바른 비밀번호로도 로그인하지 못한다")
  void ipIsBlockedAfterTenFailures() {
    String ipKey = "admin:login:fail:ip:203.0.113.9";
    MDC.put("clientIp", "203.0.113.9");
    try {
      admin();
      when(values.increment(ipKey)).thenReturn(10L);
      assertThatThrownBy(() -> service.login("op", "wrong"))
          .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ADMIN_LOGIN_FAILED);
      verify(redis).expire(eq(ipKey), eq(900L), any());
      verify(alerts).send(eq(AlertLevel.SECURITY), anyString(), anyString(), any(), anyString());

      when(values.get(ipKey)).thenReturn("10");
      when(passwordEncoder.matches("pw", "hash")).thenReturn(true);
      assertThatThrownBy(() -> service.login("op", "pw"))
          .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ADMIN_LOGIN_LOCKED);
    } finally {
      MDC.remove("clientIp");
    }
  }

  @Test
  @DisplayName("없는 아이디의 로그인 실패는 접속기록(DB)에 남기지 않는다")
  void unknownUsernameIsNotLogged() {
    when(redis.opsForValue()).thenReturn(values);
    when(repository.findByUsername("ghost")).thenReturn(Optional.empty());
    assertThatThrownBy(() -> service.login("ghost", "pw")).isInstanceOf(CustomException.class);
    verify(adminLogs, never()).logAs(any(), any(), any(), any(), any(), any());
  }

  @Test
  @DisplayName("세션 연장은 최초 로그인 시각을 유지하고, 로그인 후 8시간을 넘기지 못한다")
  void extendIsCappedAtEightHours() {
    admin();
    Instant loginAt = Instant.now().minusMillis(7 * HOUR_MS + HOUR_MS / 2);
    Claims claims = jwt.getClaims(service.extendSession(7L, loginAt));
    assertThat(claims.get("loginAt", Long.class)).isEqualTo(loginAt.toEpochMilli());
    assertThat(claims.getExpiration())
        .isBeforeOrEqualTo(Date.from(loginAt.plusMillis(JwtTokenProvider.ADMIN_SESSION_MAX_MS)));

    assertThatThrownBy(() -> service.extendSession(7L, Instant.now().minusMillis(8 * HOUR_MS)))
        .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ADMIN_SESSION_LIMIT);
    assertThatThrownBy(() -> service.extendSession(7L, null))
        .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ADMIN_SESSION_LIMIT);
  }
}
