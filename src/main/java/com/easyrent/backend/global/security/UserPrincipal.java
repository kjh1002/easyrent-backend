package com.easyrent.backend.global.security;

import com.easyrent.backend.domain.v1.user.entity.User;
import java.util.Collection;
import java.util.Collections;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/** Spring Security 인증 객체 - User 엔티티를 UserDetails로 래핑 */
@Getter
public class UserPrincipal implements UserDetails {

  private final Long id;
  private final String email;
  private final Collection<? extends GrantedAuthority> authorities;

  public UserPrincipal(Long id, String email, String role) {
    this.id = id;
    this.email = email;
    this.authorities = Collections.singletonList(new SimpleGrantedAuthority("ROLE_" + role));
  }

  public static UserPrincipal from(User user) {
    String role = user.getRole() != null ? user.getRole() : "USER";
    return new UserPrincipal(user.getId(), user.getEmail(), role);
  }

  @Override
  public String getPassword() {
    return null;
  }

  @Override
  public String getUsername() {
    return String.valueOf(id);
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
