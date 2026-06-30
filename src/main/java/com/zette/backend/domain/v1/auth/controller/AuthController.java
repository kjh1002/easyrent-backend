package com.zette.backend.domain.v1.auth.controller;

import com.zette.backend.domain.v1.auth.dto.request.FindAccountRequest;
import com.zette.backend.domain.v1.auth.dto.request.LoginRequest;
import com.zette.backend.domain.v1.auth.dto.request.RefreshRequest;
import com.zette.backend.domain.v1.auth.dto.request.SignupRequest;
import com.zette.backend.domain.v1.auth.dto.request.SmsSendRequest;
import com.zette.backend.domain.v1.auth.dto.request.SmsVerifyRequest;
import com.zette.backend.domain.v1.auth.dto.response.AuthResponse;
import com.zette.backend.domain.v1.auth.dto.response.FindAccountResponse;
import com.zette.backend.domain.v1.auth.dto.response.LogoutResponse;
import com.zette.backend.domain.v1.auth.dto.response.OAuthAuthorizeUrlResponse;
import com.zette.backend.domain.v1.auth.dto.response.RefreshResponse;
import com.zette.backend.domain.v1.auth.dto.response.SmsSendResponse;
import com.zette.backend.domain.v1.auth.dto.response.SmsVerifyResponse;
import com.zette.backend.domain.v1.auth.service.AuthService;
import com.zette.backend.domain.v1.auth.service.SmsService;
import com.zette.backend.domain.v1.auth.service.SocialAuthService;
import com.zette.backend.global.exception.CustomException;
import com.zette.backend.global.exception.ErrorCode;
import com.zette.backend.global.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 인증 API - SMS 인증, 회원가입, 로그인, 토큰 갱신, 로그아웃, 아이디 찾기 */
@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController implements AuthControllerApi {

  private final AuthService authService;
  private final SmsService smsService;
  private final SocialAuthService socialAuthService;
  private final Environment environment;

  /** OAuth 인증 URL 조회 - 프론트에서 해당 URL로 리다이렉트 (KAKAO 또는 NAVER) */
  @GetMapping("/oauth/authorize-url/{provider}")
  public ResponseEntity<OAuthAuthorizeUrlResponse> getOAuthAuthorizeUrl(
      @PathVariable String provider, HttpServletRequest request) {
    // 요청 호스트(easyrent.example.com vs api.zettepay.com)로 테넌트 판별 → 콜백/리다이렉트 분기.
    String authorizeUrl = socialAuthService.getOAuthAuthorizeUrl(provider, request.getServerName());
    return ResponseEntity.ok(
        OAuthAuthorizeUrlResponse.builder().authorizeUrl(authorizeUrl).build());
  }

  @Override
  @PostMapping("/sms/send")
  public ResponseEntity<SmsSendResponse> sendSms(@RequestBody @Valid SmsSendRequest request) {
    // 회원가입 발송이면 이미 가입된 번호인지 먼저 검사 — 중복이면 SMS 발송 없이 차단.
    if ("SIGNUP".equalsIgnoreCase(request.getPurpose())
        && authService.isPhoneTakenByActiveUser(request.getPhone())) {
      throw new CustomException(ErrorCode.PHONE_ALREADY_EXISTS);
    }
    Map<String, Object> result = smsService.sendVerificationCode(request.getPhone());
    SmsSendResponse response =
        SmsSendResponse.builder()
            .message((String) result.get("message"))
            .expiresIn((Integer) result.get("expiresIn"))
            .build();
    return ResponseEntity.ok(response);
  }

  @Override
  @PostMapping("/sms/verify")
  public ResponseEntity<SmsVerifyResponse> verifySms(@RequestBody @Valid SmsVerifyRequest request) {
    Map<String, Object> result = smsService.verifyCode(request.getPhone(), request.getCode());
    SmsVerifyResponse response =
        SmsVerifyResponse.builder()
            .verified((Boolean) result.get("verified"))
            .verifyToken((String) result.get("verifyToken"))
            .expiresIn((Integer) result.get("expiresIn"))
            .build();
    return ResponseEntity.ok(response);
  }

  @Override
  @PostMapping("/signup")
  public ResponseEntity<AuthResponse> signup(
      @AuthenticationPrincipal UserPrincipal userPrincipal,
      @RequestBody @Valid SignupRequest request) {
    AuthResponse response = authService.signup(userPrincipal.getId(), request);
    return ResponseEntity.status(HttpStatus.CREATED).body(response);
  }

  @Override
  @PostMapping("/login")
  public ResponseEntity<AuthResponse> login(@RequestBody @Valid LoginRequest request) {
    AuthResponse response = authService.login(request);
    return ResponseEntity.ok(response);
  }

  @Override
  @PostMapping("/refresh")
  public ResponseEntity<RefreshResponse> refresh(@RequestBody @Valid RefreshRequest request) {
    RefreshResponse response = authService.refresh(request.getRefreshToken());
    return ResponseEntity.ok(response);
  }

  /**
   * 토큰 갱신 (쿠키 전용)
   *
   * <p>HttpOnly refresh_token 쿠키를 사용해 Access Token 재발급 후 access_token 쿠키만 갱신한다. 프론트엔드는 body 없이 이
   * 엔드포인트를 호출하면 된다.
   */
  @PostMapping("/refresh-cookie")
  public ResponseEntity<RefreshResponse> refreshWithCookie(
      @CookieValue(name = "refresh_token", required = false) String refreshToken,
      HttpServletResponse httpServletResponse) {

    if (refreshToken == null || refreshToken.isBlank()) {
      throw new CustomException(ErrorCode.INVALID_REFRESH_TOKEN);
    }

    RefreshResponse response = authService.refresh(refreshToken);

    boolean isProd = java.util.Arrays.asList(environment.getActiveProfiles()).contains("prod");

    ResponseCookie accessCookie =
        ResponseCookie.from("access_token", response.getAccessToken())
            .httpOnly(true)
            .path("/")
            .maxAge(response.getExpiresIn())
            .sameSite("Lax")
            .secure(isProd)
            .domain(isProd ? ".zettepay.com" : null)
            .build();

    httpServletResponse.addHeader("Set-Cookie", accessCookie.toString());

    return ResponseEntity.ok(response);
  }

  @Override
  @PostMapping("/logout")
  public ResponseEntity<LogoutResponse> logout() {
    UserPrincipal principal =
        (UserPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
    authService.logout(principal.getId());
    return ResponseEntity.ok(LogoutResponse.builder().message("로그아웃되었습니다.").build());
  }

  @Override
  @PostMapping("/find-account")
  public ResponseEntity<FindAccountResponse> findAccount(
      @RequestBody @Valid FindAccountRequest request) {
    FindAccountResponse response = authService.findAccount(request);
    if (!Boolean.TRUE.equals(response.getExists())) {
      return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }
    return ResponseEntity.ok(response);
  }

  /** 토큰 검증: Bearer 유효하면 200 + { valid: true }, 만료/무효면 필터에서 401 */
  @Override
  @GetMapping("/verify")
  public ResponseEntity<Map<String, Boolean>> verify() {
    return ResponseEntity.ok(Map.of("valid", true));
  }
}
