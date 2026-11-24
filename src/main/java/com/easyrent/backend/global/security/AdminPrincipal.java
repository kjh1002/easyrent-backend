package com.easyrent.backend.global.security;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * 관리자 인증 주체. 앱 사용자({@link UserPrincipal})와 별개. 모든 관리자에게 ROLE_ADMIN 을 부여해 기존 {@code
 * hasRole('ADMIN')} 엔드포인트와 호환시키고, 역할별 권한(ROLE_SUPER_ADMIN 등)을 추가로 부여한다.
 */
@Getter
public class AdminPrincipal implements UserDetails {

  private final Long id;
  private final String username;
  private final String role;

  /** 이 요청을 인증한 토큰의 만료 시각 — 관리자 화면의 세션 남은 시간 표시용. */
  private final Instant expiresAt;

  private final Instant loginAt;

  private final Collection<? extends GrantedAuthority> authorities;

  public AdminPrincipal(Long id, String username, String role, Instant expiresAt, Instant loginAt) {
    this.id = id;
    this.username = username;
    this.role = role;
    this.expiresAt = expiresAt;
    this.loginAt = loginAt;
    this.authorities =
        List.of(
            new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("ROLE_" + role));
  }

  @Override
  public String getPassword() {
    return null;
  }

  @Override
  public boolean isAccountNonExpired() {
    return true;
  }

  @Override
  public boolean isAccountNonLocked() {
    return true;
  }

  @Override
  public boolean isCredentialsNonExpired() {
    return true;
  }

  @Override
  public boolean isEnabled() {
    return true;
  }
}
