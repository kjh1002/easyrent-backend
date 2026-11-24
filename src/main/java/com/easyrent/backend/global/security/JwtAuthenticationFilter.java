package com.easyrent.backend.global.security;

import com.easyrent.backend.domain.v1.admin.entity.AdminAccount;
import com.easyrent.backend.domain.v1.admin.repository.AdminAccountRepository;
import io.jsonwebtoken.ExpiredJwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

/** JWT 인증 필터 - Bearer 토큰 추출/검증 후 SecurityContext에 사용자 정보 설정 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

  public static final String AUTH_ERROR_ATTRIBUTE = "auth_error";
  public static final String AUTH_ERROR_EXPIRED = "expired";
  public static final String AUTH_ERROR_INVALID = "invalid";

  private static final String AUTHORIZATION_HEADER = "Authorization";
  private static final String BEARER_PREFIX = "Bearer ";
  private static final String ACCESS_TOKEN_COOKIE_NAME = "access_token";

  private final JwtTokenProvider jwtTokenProvider;
  private final CustomUserDetailsService userDetailsService;
  private final AdminAccountRepository adminAccountRepository;

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {
    String jwt = getJwtFromRequest(request);

    if (StringUtils.hasText(jwt)) {
      try {
        var claims = jwtTokenProvider.getClaims(jwt); // 검증 포함

        if ("ADMIN".equals(claims.get("principal", String.class))) {
          // 관리자 토큰 — 단, 보호 자원 접근은 ACCESS 타입만(MFA_CHALLENGE 는 OTP 검증 전용이라 제외).
          if ("ACCESS".equals(claims.get("type", String.class))) {
            Long adminId = Long.parseLong(claims.getSubject());
            AdminAccount admin =
                adminAccountRepository
                    .findById(adminId)
                    .filter(AdminAccount::isEnabled)
                    .orElseThrow(() -> new IllegalArgumentException("Admin account disabled"));
            Long loginAt = claims.get("loginAt", Long.class);
            var principal =
                new AdminPrincipal(
                    adminId,
                    admin.getUsername(),
                    admin.getRole().name(),
                    claims.getExpiration().toInstant(),
                    loginAt == null ? null : Instant.ofEpochMilli(loginAt));
            var authentication =
                new UsernamePasswordAuthenticationToken(
                    principal, null, principal.getAuthorities());
            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authentication);
          }
        } else {
          // 사용자 토큰도 ACCESS 타입만 인증으로 인정 — REFRESH/VERIFY 토큰을 Bearer 로 내도 통과 불가.
          if (!"ACCESS".equals(claims.get("type", String.class))) {
            throw new IllegalArgumentException("Access token required");
          }
          Long userId = Long.parseLong(claims.getSubject());
          var userDetails = userDetailsService.loadUserById(userId);
          var authentication =
              new UsernamePasswordAuthenticationToken(
                  userDetails, null, userDetails.getAuthorities());
          authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
          SecurityContextHolder.getContext().setAuthentication(authentication);
        }
      } catch (ExpiredJwtException e) {
        request.setAttribute(AUTH_ERROR_ATTRIBUTE, AUTH_ERROR_EXPIRED);
        log.debug("Expired JWT token: {}", e.getMessage());
      } catch (Exception e) {
        request.setAttribute(AUTH_ERROR_ATTRIBUTE, AUTH_ERROR_INVALID);
        log.debug("Invalid JWT token: {}", e.getMessage());
      }
    }

    filterChain.doFilter(request, response);
  }

  private String getJwtFromRequest(HttpServletRequest request) {
    // 1. Authorization 헤더에서 Bearer 토큰 우선 추출
    String bearerToken = request.getHeader(AUTHORIZATION_HEADER);
    if (StringUtils.hasText(bearerToken) && bearerToken.startsWith(BEARER_PREFIX)) {
      return bearerToken.substring(BEARER_PREFIX.length());
    }

    // 2. 헤더에 없으면 HttpOnly 쿠키(access_token)에서 JWT 추출
    //
    // 같은 이름의 쿠키가 여러 개 올 수 있다: 사용자 앱은 access_token 을 Domain=.easyrent.example.com
    // 으로 심으므로 admin.easyrent.example.com 요청에도 함께 실려 오고, 관리자 콘솔의 host-only
    // 쿠키와 이름이 겹친다. 브라우저의 쿠키 순서는 보장되지 않으므로 "첫 번째" 를 집으면
    // 사용자 토큰이 관리자 토큰을 가려 어드민 API 가 403 으로 튕길 수 있다.
    // → admin API 요청(/api/v1/admin/**)에서는 principal=ADMIN 인 토큰을 우선 선택한다.
    Cookie[] cookies = request.getCookies();
    if (cookies != null) {
      boolean preferAdmin = request.getRequestURI().startsWith("/api/v1/admin/");
      String first = null;
      for (Cookie cookie : cookies) {
        if (!ACCESS_TOKEN_COOKIE_NAME.equals(cookie.getName())
            || !StringUtils.hasText(cookie.getValue())) {
          continue;
        }
        if (first == null) {
          first = cookie.getValue();
          if (!preferAdmin) {
            return first;
          }
        }
        if (preferAdmin && isAdminToken(cookie.getValue())) {
          return cookie.getValue();
        }
      }
      if (first != null) {
        return first;
      }
    }

    // 3. 둘 다 없으면 null
    return null;
  }

  /** 유효한(서명·만료 통과) 관리자 토큰인지 확인. 만료/위조면 false → 다른 후보로 폴백. */
  private boolean isAdminToken(String token) {
    try {
      return "ADMIN".equals(jwtTokenProvider.getClaims(token).get("principal", String.class));
    } catch (Exception e) {
      return false;
    }
  }
}
