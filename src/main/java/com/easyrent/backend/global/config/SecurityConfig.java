package com.easyrent.backend.global.config;

import com.easyrent.backend.global.alert.AlertNotifier;
import com.easyrent.backend.global.logging.RequestLoggingFilter;
import com.easyrent.backend.global.security.JwtAccessDeniedHandler;
import com.easyrent.backend.global.security.JwtAuthenticationEntryPoint;
import com.easyrent.backend.global.security.JwtAuthenticationFilter;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authorization.AuthorizationManager;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.RequestAuthorizationContext;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.SecurityContextHolderFilter;
import org.springframework.security.web.util.matcher.IpAddressMatcher;

/**
 * Spring Security 설정 - PUBLIC_PATHS만 permitAll, admin은 ADMIN 역할, 나머지는 JWT 인증 필요 (CORS는 nginx에서 처리)
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
@RequiredArgsConstructor
public class SecurityConfig {

  /** 인증 없이 접근 허용 경로 (결제 콜백, Swagger, 회원가입/로그인, OAuth 콜백 등) */
  private static final String[] PUBLIC_PATHS = {
    "/admin.html",
    "/login/oauth2/code/**",
    "/api/v1/auth/oauth/authorize-url/**",
    "/api/v1/auth/sms/send",
    "/api/v1/auth/sms/verify",
    "/api/v1/admin/auth/login",
    "/api/v1/admin/auth/verify-otp",
    "/api/v1/admin/auth/2fa/setup-first",
    "/api/v1/admin/auth/2fa/enable-first",
    "/api/v1/auth/refresh",
    "/api/v1/auth/refresh-cookie",
    "/api/v1/auth/find-account",
    "/api/v1/public/faqs/**",
    "/api/v1/public/notices/**",
    "/api/v1/public/terms/**",
    "/api/v1/public/home/**",
    "/api/v1/public/benefit/**",
    "/api/v1/users/restore",
    "/api/v1/payments/success",
    "/api/v1/payments/fail",
    "/api/v1/payments/fail-redirect/**",
    "/api/v1/payments/success-redirect/**",
    // 빅스페이먼츠 이체 결과 웹훅 — 인증 헤더가 없는 콜백이라 경로 토큰으로 보호(컨트롤러에서 검증)
    "/api/v1/webhooks/bigs/**",
  };

  /** Prometheus 스크레이프가 접근하는 액추에이터 경로. 이 3개 외에는 노출 자체를 하지 않는다. */
  private static final String[] ACTUATOR_PATHS = {
    "/actuator/health", "/actuator/prometheus", "/actuator/info",
  };

  private static final String[] UNUSED_ADMIN_PII_PATHS = {
    "/api/v1/admin/users/**",
    "/api/v1/admin/payments",
    "/api/v1/admin/contracts",
    "/api/v1/admin/contracts/pending-review",
    "/api/v1/admin/contracts/*/file-url",
    "/api/v1/admin/contracts/*/file-versions",
    "/api/v1/admin/refunds",
  };

  private final JwtAuthenticationFilter jwtAuthenticationFilter;
  private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
  private final JwtAccessDeniedHandler jwtAccessDeniedHandler;

  /** 5xx 응답 알림용 — 액세스 로그 필터가 스프링 빈이 아니라 여기서 넘겨준다. */
  private final AlertNotifier alertNotifier;

  /** 액추에이터 접근을 허용할 대역. 기본은 사설망(be1/be2/db/lb 전부 10.0.0.0/8 안에 있다). */
  @Value("${management.access.allowed-cidr:10.0.0.0/8}")
  private String actuatorAllowedCidr;

  /**
   * 액추에이터 접근 판정 — 인증 없이 통과시키되 출처를 두 겹으로 제한한다.
   *
   * <ol>
   *   <li>소켓 상대 IP 가 사설망(10.0.0.0/8) 이어야 한다.
   *   <li>{@code X-Forwarded-For} 가 없어야 한다. nginx 는 프록시하는 모든 요청에 이 헤더를 붙이므로, 헤더가 있다는 건 인터넷에서 LB 를
   *       거쳐 들어온 요청이라는 뜻이다. LB 자체도 사설 IP(10.0.2.5) 라 IP 검사만으로는 인터넷 경유 요청을 걸러내지 못한다.
   * </ol>
   *
   * <p>nginx 쪽에서도 {@code /actuator} 를 404 로 막아두지만(설정 실수 대비), 앱 단독으로도 안전해야 하므로 여기서 다시 막는다.
   */
  /**
   * 관리자 API 접근 판정. 최고 관리자·운영 관리자는 전부 허용, 그 외 역할(단지 중간관리자)은 {@link #viewerAllowed} 허용 목록만 통과한다. 새
   * 관리자 API 는 목록에 넣지 않는 한 중간관리자에게 닫혀 있다(기본 거부).
   */
  private static AuthorizationManager<RequestAuthorizationContext> adminAccess() {
    return (authentication, context) -> {
      java.util.Set<String> roles =
          org.springframework.security.core.authority.AuthorityUtils.authorityListToSet(
              authentication.get().getAuthorities());
      HttpServletRequest request = context.getRequest();
      boolean full = roles.contains("ROLE_SUPER_ADMIN") || roles.contains("ROLE_OPERATOR");
      return new AuthorizationDecision(
          roles.contains("ROLE_ADMIN")
              && (full || viewerAllowed(request.getMethod(), request.getRequestURI())));
    };
  }

  /** 단지 중간관리자에게 허용하는 관리자 API — 본인 계정(로그인 유지·비밀번호·2FA)과 회원·거래 조회에 필요한 것만. */
  static boolean viewerAllowed(String method, String path) {
    if (path.startsWith("/api/v1/admin/auth/")) {
      return true;
    }
    return switch (method + " " + path) {
      case "GET /api/v1/admin/console/bootstrap",
              "GET /api/v1/admin/console/notifications",
              "POST /api/v1/admin/audit/pii-access" ->
          true;
      default -> false;
    };
  }

  private AuthorizationManager<RequestAuthorizationContext> privateNetworkOnly() {
    IpAddressMatcher allowedNetwork = new IpAddressMatcher(actuatorAllowedCidr);
    return (authentication, context) -> {
      HttpServletRequest request = context.getRequest();
      boolean viaProxy = request.getHeader("X-Forwarded-For") != null;
      return new AuthorizationDecision(!viaProxy && allowedNetwork.matches(request));
    };
  }

  @Bean
  public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    http.csrf(AbstractHttpConfigurer::disable)
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(
            auth ->
                auth.requestMatchers(ACTUATOR_PATHS)
                    .access(privateNetworkOnly())
                    // 모니터링 수집기 전용 내부 경로 — 액추에이터와 같은 기준(사설망 직접 호출만)
                    .requestMatchers("/internal/**")
                    .access(privateNetworkOnly())
                    .requestMatchers(PUBLIC_PATHS)
                    .permitAll()
                    .requestMatchers(HttpMethod.GET, UNUSED_ADMIN_PII_PATHS)
                    .denyAll()
                    .requestMatchers("/api/v1/admin/**")
                    .access(adminAccess())
                    .anyRequest()
                    .authenticated())
        .exceptionHandling(
            ex ->
                ex.authenticationEntryPoint(jwtAuthenticationEntryPoint)
                    .accessDeniedHandler(jwtAccessDeniedHandler))
        .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
        // 액세스 로그 + traceId. SecurityContextHolderFilter 바로 뒤(체인 안쪽)에 두어야
        // 요청 종료 시점에 SecurityContext 가 아직 살아 있어 사용자 식별자를 남길 수 있다.
        // @Component 로 두면 서블릿 컨테이너에 중복 등록되므로 여기서 직접 생성한다.
        .addFilterAfter(new RequestLoggingFilter(alertNotifier), SecurityContextHolderFilter.class);

    return http.build();
  }

  @Bean
  public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }
}
