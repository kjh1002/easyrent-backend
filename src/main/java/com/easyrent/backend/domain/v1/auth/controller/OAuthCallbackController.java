package com.easyrent.backend.domain.v1.auth.controller;

import com.easyrent.backend.domain.v1.auth.dto.response.AuthResponse;
import com.easyrent.backend.domain.v1.auth.service.SocialAuthService;
import com.easyrent.backend.global.exception.CustomException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.env.Environment;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * OAuth 콜백 컨트롤러 - 카카오/네이버 로그인 후 리다이렉트되는 백엔드 URL
 *
 * <p>처리 흐름: code 수신 → 토큰 교환 → 사용자 정보 조회 → 로그인/회원가입 → JWT 쿠키 설정 → 프론트 리다이렉트
 */
@Slf4j
@Controller
@RequiredArgsConstructor
public class OAuthCallbackController {

  private static final String ACCESS_TOKEN_COOKIE_NAME = "access_token";
  private static final String REFRESH_TOKEN_COOKIE_NAME = "refresh_token";
  private static final int COOKIE_MAX_AGE_ACCESS = 3600; // 1시간 (초)
  private static final int COOKIE_MAX_AGE_REFRESH = 604800; // 7일 (초)

  private final SocialAuthService socialAuthService;
  private final Environment environment;

  /**
   * 카카오 OAuth 콜백
   *
   * <p>GET /login/oauth2/code/kakao/callback?code=xxx&state=xxx
   */
  @GetMapping("/login/oauth2/code/kakao/callback")
  public void kakaoCallback(
      @RequestParam(required = false) String code,
      @RequestParam(required = false) String error,
      @RequestParam(required = false) String error_description,
      HttpServletRequest request,
      HttpServletResponse response)
      throws IOException {
    handleCallback("KAKAO", code, error, error_description, request, response);
  }

  /**
   * 네이버 OAuth 콜백
   *
   * <p>GET /login/oauth2/code/naver/callback?code=xxx&state=xxx
   */
  @GetMapping("/login/oauth2/code/naver/callback")
  public void naverCallback(
      @RequestParam(required = false) String code,
      @RequestParam(required = false) String error,
      @RequestParam(required = false) String error_description,
      HttpServletRequest request,
      HttpServletResponse response)
      throws IOException {
    handleCallback("NAVER", code, error, error_description, request, response);
  }

  private void handleCallback(
      String provider,
      String code,
      String error,
      String errorDescription,
      HttpServletRequest request,
      HttpServletResponse response)
      throws IOException {
    // 콜백을 받은 호스트로 테넌트 판별 (slp 콜백은 slp 도메인에서 받음 → 쿠키·리다이렉트가 그 도메인).
    String host = request.getServerName();
    String redirectUri = socialAuthService.getFrontendRedirectUri(host);

    // OAuth 에러 (사용자 취소 등)
    if (error != null && !error.isBlank()) {
      log.warn("OAuth {} 에러: {} - {}", provider, error, errorDescription);
      String redirectUrl =
          buildRedirectUrl(redirectUri, error, errorDescription != null ? errorDescription : "");
      response.sendRedirect(redirectUrl);
      return;
    }

    // code 없음
    if (code == null || code.isBlank()) {
      log.warn("OAuth {} 콜백: code 없음", provider);
      String redirectUrl = buildRedirectUrl(redirectUri, "missing_code", "missing_code");
      response.sendRedirect(redirectUrl);
      return;
    }

    try {
      AuthResponse authResponse = socialAuthService.processOAuthCallback(provider, code, host);

      // JWT를 HttpOnly 쿠키에 설정 (쿠키 도메인은 콜백 호스트 기준)
      setAuthCookies(response, authResponse.getAccessToken(), authResponse.getRefreshToken(), host);

      // 휴면 자동 해제된 경우 프론트가 토스트 노출하도록 쿼리 신호 추가.
      String successRedirect = redirectUri;
      if (Boolean.TRUE.equals(authResponse.getDormancyRestored())) {
        successRedirect =
            UriComponentsBuilder.fromUriString(redirectUri)
                .queryParam("dormancy_restored", "1")
                .build()
                .encode(StandardCharsets.UTF_8)
                .toUriString();
      }
      response.sendRedirect(successRedirect);
    } catch (CustomException e) {
      log.warn("OAuth {} 처리 실패: {}", provider, e.getMessage());
      String redirectUrl =
          buildRedirectUrl(redirectUri, e.getErrorCode().getCode(), e.getErrorCode().getCode());
      response.sendRedirect(redirectUrl);
    } catch (Exception e) {
      log.error("OAuth {} 처리 중 예외", provider, e);
      String redirectUrl = buildRedirectUrl(redirectUri, "OAUTH_FAILED", "oauth_failed");
      response.sendRedirect(redirectUrl);
    }
  }

  /** Location 헤더는 ASCII만 허용. 한글 등 비ASCII는 UTF-8 percent-encoding 적용. 프론트는 error 코드로 메시지 매핑. */
  private String buildRedirectUrl(String redirectUri, String error, String errorDescription) {
    return UriComponentsBuilder.fromUriString(redirectUri)
        .queryParam("error", error)
        .queryParam("error_description", errorDescription)
        .build()
        .encode(StandardCharsets.UTF_8)
        .toUriString();
  }

  /**
   * JWT를 HttpOnly 쿠키로 설정. 쿠키 도메인은 콜백 호스트 기준:
   *
   * <ul>
   *   <li>*.easyrent.example.com → {@code .easyrent.example.com} (www 등 서브도메인 공유)
   *   <li>그 외(화이트라벨 도메인) → host-only (해당 도메인에만 박힘)
   *   <li>로컬(비prod) → 도메인 없음 + HTTP 허용
   * </ul>
   */
  private void setAuthCookies(
      HttpServletResponse response, String accessToken, String refreshToken, String host) {
    boolean isProd = java.util.Arrays.asList(environment.getActiveProfiles()).contains("prod");
    String cookieDomain = cookieDomainForHost(host, isProd);

    ResponseCookie accessCookie =
        ResponseCookie.from(ACCESS_TOKEN_COOKIE_NAME, accessToken)
            .httpOnly(true)
            .path("/")
            .maxAge(COOKIE_MAX_AGE_ACCESS)
            .sameSite("Lax")
            .secure(isProd)
            .domain(cookieDomain)
            .build();

    ResponseCookie refreshCookie =
        ResponseCookie.from(REFRESH_TOKEN_COOKIE_NAME, refreshToken)
            .httpOnly(true)
            .path("/")
            .maxAge(COOKIE_MAX_AGE_REFRESH)
            .sameSite("Lax")
            .secure(isProd)
            .domain(cookieDomain)
            .build();

    // 쿠키 도메인 전환기 가드 — 과거 host-only 동명 쿠키를 만료시킨다 (AuthController 와 동일 규칙).
    if (cookieDomain != null) {
      response.addHeader(
          "Set-Cookie",
          ResponseCookie.from("access_token", "")
              .httpOnly(true)
              .path("/")
              .maxAge(0)
              .sameSite("Lax")
              .secure(isProd)
              .build()
              .toString());
      response.addHeader(
          "Set-Cookie",
          ResponseCookie.from("refresh_token", "")
              .httpOnly(true)
              .path("/")
              .maxAge(0)
              .sameSite("Lax")
              .secure(isProd)
              .build()
              .toString());
    }
    response.addHeader("Set-Cookie", accessCookie.toString());
    response.addHeader("Set-Cookie", refreshCookie.toString());
  }

  /** easyrent.example.com 계열(www 포함)은 공유 쿠키, 그 외는 host-only(null). */
  private String cookieDomainForHost(String host, boolean isProd) {
    if (!isProd) return null;
    if (host != null
        && (host.equals("easyrent.example.com") || host.endsWith(".easyrent.example.com"))) {
      return ".easyrent.example.com";
    }
    return null; // host-only — 화이트라벨 도메인에만 쿠키 박힘
  }
}
