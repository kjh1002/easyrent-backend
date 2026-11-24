package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.domain.v1.admin.entity.AdminAccount;
import com.easyrent.backend.domain.v1.admin.service.AdminAuthService;
import com.easyrent.backend.global.security.AdminPrincipal;
import com.easyrent.backend.global.security.JwtTokenProvider;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.constraints.NotBlank;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 관리자 인증 API — 서버측 아이디/비밀번호 + 선택적 TOTP 2FA. 소셜 로그인 경유하지 않는다. */
@RestController
@RequestMapping("/api/v1/admin/auth")
@RequiredArgsConstructor
@Tag(name = "관리자 인증", description = "관리자 로그인/2FA")
public class AdminAuthController {

  private static final String ACCESS_TOKEN_COOKIE_NAME = "access_token";
  private static final int COOKIE_MAX_AGE_ACCESS = 3600;

  private final AdminAuthService adminAuthService;
  private final Environment environment;
  private final JwtTokenProvider jwtTokenProvider;

  @PostMapping("/login")
  @Operation(summary = "관리자 로그인(1차) — 2FA 켜져 있으면 mfaToken 반환")
  public Map<String, Object> login(@RequestBody LoginRequest req, HttpServletResponse response) {
    AdminAuthService.LoginResult result =
        adminAuthService.login(req.getUsername(), req.getPassword());
    return toLoginResponse(result, response);
  }

  @PostMapping("/logout")
  @Operation(summary = "관리자 로그아웃 — access_token 쿠키 제거")
  public Map<String, Object> logout(
      @AuthenticationPrincipal AdminPrincipal principal, HttpServletResponse response) {
    adminAuthService.logLogout(principal.getId(), principal.getUsername());
    boolean isProd = Arrays.asList(environment.getActiveProfiles()).contains("prod");
    ResponseCookie cleared =
        ResponseCookie.from(ACCESS_TOKEN_COOKIE_NAME, "")
            .httpOnly(true)
            .path("/")
            .maxAge(0)
            .sameSite("Lax")
            .secure(isProd)
            .build();
    response.addHeader("Set-Cookie", cleared.toString());
    return Map.of("message", "로그아웃되었습니다.");
  }

  @PostMapping("/verify-otp")
  @Operation(summary = "관리자 2FA OTP 검증 → 액세스 토큰 발급")
  public Map<String, Object> verifyOtp(
      @RequestBody VerifyOtpRequest req, HttpServletResponse response) {
    AdminAuthService.LoginResult result =
        adminAuthService.verifyOtp(req.getMfaToken(), req.getOtp());
    return toLoginResponse(result, response);
  }

  @PostMapping("/2fa/setup-first")
  @Operation(summary = "첫 로그인 2FA 강제 등록 시작 — 셋업 토큰으로 시크릿/otpauth URL 반환")
  public Map<String, Object> setup2faFirst(@RequestBody SetupFirstRequest req) {
    AdminAuthService.TotpSetup setup = adminAuthService.setupTotpFirst(req.getSetupToken());
    return Map.of("secret", setup.secret(), "otpAuthUrl", setup.otpAuthUrl());
  }

  @PostMapping("/2fa/enable-first")
  @Operation(summary = "첫 로그인 2FA 등록 완료 — 셋업 토큰+OTP 검증 후 액세스 토큰 발급(로그인 완료)")
  public Map<String, Object> enable2faFirst(
      @RequestBody EnableFirstRequest req, HttpServletResponse response) {
    AdminAuthService.LoginResult result =
        adminAuthService.enableTotpFirst(req.getSetupToken(), req.getOtp());
    return toLoginResponse(result, response);
  }

  @GetMapping("/me")
  @Operation(summary = "현재 관리자 정보")
  public Map<String, Object> me(@AuthenticationPrincipal AdminPrincipal principal) {
    Map<String, Object> body = adminSummary(adminAuthService.get(principal.getId()));
    body.put("sessionExpiresAt", principal.getExpiresAt().toEpochMilli());
    return body;
  }

  @PostMapping("/extend")
  @Operation(summary = "로그인 연장 — 남은 시간을 다시 1시간으로 초기화")
  public Map<String, Object> extend(
      @AuthenticationPrincipal AdminPrincipal principal, HttpServletResponse response) {
    String token = adminAuthService.extendSession(principal.getId(), principal.getLoginAt());
    setAdminAccessCookie(response, token);
    return Map.of("sessionExpiresAt", expiresAtOf(token));
  }

  @PostMapping("/change-password")
  @Operation(summary = "비밀번호 변경")
  public Map<String, Object> changePassword(
      @AuthenticationPrincipal AdminPrincipal principal, @RequestBody ChangePasswordRequest req) {
    adminAuthService.changePassword(
        principal.getId(), req.getCurrentPassword(), req.getNewPassword());
    return Map.of("message", "비밀번호가 변경되었습니다.");
  }

  @PostMapping("/2fa/setup")
  @Operation(summary = "2FA 설정 시작 — 시크릿/otpauth URL 반환(인증앱 등록용)")
  public Map<String, Object> setup2fa(@AuthenticationPrincipal AdminPrincipal principal) {
    AdminAuthService.TotpSetup setup = adminAuthService.setupTotp(principal.getId());
    return Map.of("secret", setup.secret(), "otpAuthUrl", setup.otpAuthUrl());
  }

  @PostMapping("/2fa/enable")
  @Operation(summary = "2FA 활성화 — 인증앱 OTP 검증")
  public Map<String, Object> enable2fa(
      @AuthenticationPrincipal AdminPrincipal principal, @RequestBody OtpRequest req) {
    adminAuthService.enableTotp(principal.getId(), req.getOtp());
    return Map.of("message", "2단계 인증이 활성화되었습니다.");
  }

  @PostMapping("/2fa/disable")
  @Operation(summary = "2FA 해제 — 비밀번호 확인")
  public Map<String, Object> disable2fa(
      @AuthenticationPrincipal AdminPrincipal principal, @RequestBody ChangePasswordRequest req) {
    adminAuthService.disableTotp(principal.getId(), req.getCurrentPassword());
    return Map.of("message", "2단계 인증이 해제되었습니다.");
  }

  private Map<String, Object> toLoginResponse(
      AdminAuthService.LoginResult result, HttpServletResponse response) {
    Map<String, Object> body = new HashMap<>();
    body.put("mfaRequired", result.mfaRequired());
    body.put("setupRequired", result.setupRequired());
    if (result.mfaRequired()) {
      body.put("mfaToken", result.mfaToken());
    } else if (result.setupRequired()) {
      body.put("setupToken", result.setupToken());
    } else {
      // 로그인 완료 — 액세스 토큰은 httpOnly 쿠키로만 내려보낸다(JS 접근 차단 → XSS 탈취 방지).
      // 응답 body 에는 토큰을 넣지 않는다.
      setAdminAccessCookie(response, result.accessToken());
      body.put("loggedIn", true);
      body.put("admin", adminSummary(result.admin()));
      body.put("sessionExpiresAt", expiresAtOf(result.accessToken()));
    }
    return body;
  }

  /** 액세스 토큰을 httpOnly 쿠키로 설정. same-origin(admin.easyrent.example.com/api) 이라 SameSite=Lax 로 충분. */
  private void setAdminAccessCookie(HttpServletResponse response, String accessToken) {
    boolean isProd = Arrays.asList(environment.getActiveProfiles()).contains("prod");
    ResponseCookie cookie =
        ResponseCookie.from(ACCESS_TOKEN_COOKIE_NAME, accessToken)
            .httpOnly(true)
            .path("/")
            .maxAge(COOKIE_MAX_AGE_ACCESS)
            .sameSite("Lax")
            .secure(isProd)
            .build();
    response.addHeader("Set-Cookie", cookie.toString());
  }

  private long expiresAtOf(String token) {
    return jwtTokenProvider.getClaims(token).getExpiration().getTime();
  }

  static Map<String, Object> adminSummary(AdminAccount a) {
    Map<String, Object> m = new HashMap<>();
    m.put("id", a.getId());
    m.put("username", a.getUsername());
    m.put("name", a.getName());
    m.put("role", a.getRole().name());
    m.put("totpEnabled", a.isTotpEnabled());
    m.put("complexId", a.getComplexId());
    return m;
  }

  @Getter
  public static class LoginRequest {
    @NotBlank private String username;
    @NotBlank private String password;
  }

  @Getter
  public static class VerifyOtpRequest {
    @NotBlank private String mfaToken;
    @NotBlank private String otp;
  }

  @Getter
  public static class ChangePasswordRequest {
    @NotBlank private String currentPassword;
    private String newPassword;
  }

  @Getter
  public static class OtpRequest {
    @NotBlank private String otp;
  }

  @Getter
  public static class SetupFirstRequest {
    @NotBlank private String setupToken;
  }

  @Getter
  public static class EnableFirstRequest {
    @NotBlank private String setupToken;
    @NotBlank private String otp;
  }
}
