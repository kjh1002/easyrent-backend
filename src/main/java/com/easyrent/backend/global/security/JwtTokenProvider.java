package com.easyrent.backend.global.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.UnsupportedJwtException;
import io.jsonwebtoken.security.Keys;
import io.jsonwebtoken.security.SignatureException;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import javax.crypto.SecretKey;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** JWT 토큰 발급/검증 - Access, Refresh, Verify 토큰 생성 및 파싱 */
@Slf4j
@Component
public class JwtTokenProvider {

  public static final long ADMIN_SESSION_MAX_MS = 8 * 60 * 60 * 1000L;

  private final SecretKey secretKey;
  private final long accessTokenExpiration;
  private final long refreshTokenExpiration;

  public JwtTokenProvider(
      @Value("${jwt.secret}") String secret,
      @Value("${jwt.access-token-expiration:3600000}") long accessTokenExpiration,
      @Value("${jwt.refresh-token-expiration:604800000}") long refreshTokenExpiration) {
    this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    this.accessTokenExpiration = accessTokenExpiration;
    this.refreshTokenExpiration = refreshTokenExpiration;
  }

  public String createAccessToken(Long userId, String email, String role, Boolean signupCompleted) {
    Date now = new Date();
    Date expiryDate = new Date(now.getTime() + accessTokenExpiration);

    return Jwts.builder()
        .subject(String.valueOf(userId))
        .claim("email", email)
        .claim("role", role)
        .claim("signupCompleted", signupCompleted)
        .claim("type", "ACCESS")
        .issuedAt(now)
        .expiration(expiryDate)
        .signWith(secretKey)
        .compact();
  }

  /** 관리자 액세스 토큰 — principal=ADMIN 으로 사용자 토큰과 구분. subject=adminId. */
  public String createAdminAccessToken(Long adminId, String username, String role, Date loginAt) {
    Date now = new Date();
    Date expiryDate =
        new Date(
            Math.min(
                now.getTime() + accessTokenExpiration, loginAt.getTime() + ADMIN_SESSION_MAX_MS));
    return Jwts.builder()
        .subject(String.valueOf(adminId))
        .claim("principal", "ADMIN")
        .claim("username", username)
        .claim("role", role)
        .claim("type", "ACCESS")
        .claim("loginAt", loginAt.getTime())
        .issuedAt(now)
        .expiration(expiryDate)
        .signWith(secretKey)
        .compact();
  }

  /** 2FA 1차(비번) 통과 후 OTP 입력을 위한 단기 챌린지 토큰(5분). 이 토큰으로는 보호 자원 접근 불가. */
  public String createAdminMfaChallengeToken(Long adminId) {
    Date now = new Date();
    Date expiryDate = new Date(now.getTime() + 300_000); // 5분
    return Jwts.builder()
        .subject(String.valueOf(adminId))
        .claim("principal", "ADMIN")
        .claim("type", "MFA_CHALLENGE")
        .issuedAt(now)
        .expiration(expiryDate)
        .signWith(secretKey)
        .compact();
  }

  /** 첫 로그인 시 2FA 강제 등록을 위한 단기 셋업 토큰(10분). 이 토큰으로는 2FA 설정/활성화만 가능. */
  public String createAdminMfaSetupToken(Long adminId) {
    Date now = new Date();
    Date expiryDate = new Date(now.getTime() + 600_000); // 10분
    return Jwts.builder()
        .subject(String.valueOf(adminId))
        .claim("principal", "ADMIN")
        .claim("type", "MFA_SETUP")
        .issuedAt(now)
        .expiration(expiryDate)
        .signWith(secretKey)
        .compact();
  }

  /** 토큰의 claims 반환(검증 포함). 실패 시 예외. */
  public Claims getClaims(String token) {
    return parseToken(token);
  }

  public String createRefreshToken(Long userId) {
    Date now = new Date();
    Date expiryDate = new Date(now.getTime() + refreshTokenExpiration);

    return Jwts.builder()
        .subject(String.valueOf(userId))
        .claim("type", "REFRESH")
        .issuedAt(now)
        .expiration(expiryDate)
        .signWith(secretKey)
        .compact();
  }

  public String createVerifyToken(String phone) {
    Date now = new Date();
    Date expiryDate = new Date(now.getTime() + 600000); // 10분

    return Jwts.builder()
        .subject(phone)
        .claim("type", "VERIFY")
        .issuedAt(now)
        .expiration(expiryDate)
        .signWith(secretKey)
        .compact();
  }

  public Long getUserIdFromToken(String token) {
    Claims claims = parseToken(token);
    return Long.parseLong(claims.getSubject());
  }

  /** SMS 인증으로 발급된 VERIFY 토큰인지. ACCESS/REFRESH 토큰은 서명이 같아 type 으로만 구분된다. */
  public boolean isVerifyToken(String token) {
    try {
      return "VERIFY".equals(parseToken(token).get("type", String.class));
    } catch (JwtException | IllegalArgumentException e) {
      return false;
    }
  }

  public String getPhoneFromVerifyToken(String token) {
    Claims claims = parseToken(token);
    return claims.getSubject();
  }

  /** 토큰 파싱 + 검증. 실패 시 예외(ExpiredJwtException 등)를 그대로 던진다. */
  public void parseAndValidate(String token) {
    parseToken(token);
  }

  public boolean validateToken(String token) {
    try {
      parseToken(token);
      return true;
    } catch (SignatureException e) {
      log.warn("Invalid JWT signature");
    } catch (MalformedJwtException e) {
      log.warn("Invalid JWT token");
    } catch (ExpiredJwtException e) {
      log.warn("Expired JWT token");
    } catch (UnsupportedJwtException e) {
      log.warn("Unsupported JWT token");
    } catch (IllegalArgumentException e) {
      log.warn("JWT claims string is empty");
    }
    return false;
  }

  public long getAccessTokenExpirationMs() {
    return accessTokenExpiration;
  }

  private Claims parseToken(String token) {
    return Jwts.parser().verifyWith(secretKey).build().parseSignedClaims(token).getPayload();
  }
}
