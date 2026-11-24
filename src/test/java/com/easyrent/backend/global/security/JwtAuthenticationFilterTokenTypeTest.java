package com.easyrent.backend.global.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.admin.entity.AdminAccount;
import com.easyrent.backend.domain.v1.admin.entity.AdminRole;
import com.easyrent.backend.domain.v1.admin.repository.AdminAccountRepository;
import java.util.Date;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;

/** 사용자 인증은 ACCESS 토큰만 인정한다 — 같은 키로 서명된 REFRESH/VERIFY 토큰을 Bearer 로 내도 통과 불가. */
@Tag("unit")
class JwtAuthenticationFilterTokenTypeTest {

  private final JwtTokenProvider jwt =
      new JwtTokenProvider(
          "test-secret-key-for-access-token-type-check-0123456789", 3600000, 604800000);
  private final CustomUserDetailsService userDetailsService = mock(CustomUserDetailsService.class);
  private final AdminAccountRepository adminAccounts = mock(AdminAccountRepository.class);
  private final JwtAuthenticationFilter filter =
      new JwtAuthenticationFilter(jwt, userDetailsService, adminAccounts);

  @AfterEach
  void clear() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void accessTokenAuthenticates() throws Exception {
    when(userDetailsService.loadUserById(anyLong()))
        .thenReturn(User.withUsername("1").password("").roles("USER").build());
    run(jwt.createAccessToken(1L, "a@b.c", "USER", true));
    assertThat(SecurityContextHolder.getContext().getAuthentication()).isNotNull();
  }

  @Test
  void refreshAndVerifyTokensAreRejected() throws Exception {
    for (String token : new String[] {jwt.createRefreshToken(1L), jwt.createVerifyToken("0101")}) {
      MockHttpServletRequest request = run(token);
      assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
      assertThat(request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE))
          .isEqualTo(JwtAuthenticationFilter.AUTH_ERROR_INVALID);
      SecurityContextHolder.clearContext();
    }
  }

  @Test
  void adminTokenFollowsCurrentAccountState() throws Exception {
    AdminAccount admin =
        AdminAccount.builder().username("op").password("hash").role(AdminRole.OPERATOR).build();
    when(adminAccounts.findById(7L)).thenReturn(Optional.of(admin));
    String token = jwt.createAdminAccessToken(7L, "op", "SUPER_ADMIN", new Date());

    run(token);
    assertThat(SecurityContextHolder.getContext().getAuthentication().getAuthorities())
        .extracting(Object::toString)
        .containsExactlyInAnyOrder("ROLE_ADMIN", "ROLE_OPERATOR");
    SecurityContextHolder.clearContext();

    admin.setEnabled(false);
    MockHttpServletRequest request = run(token);
    assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    assertThat(request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE))
        .isEqualTo(JwtAuthenticationFilter.AUTH_ERROR_INVALID);
  }

  private MockHttpServletRequest run(String token) throws Exception {
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/users/me");
    request.addHeader("Authorization", "Bearer " + token);
    filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
    return request;
  }
}
