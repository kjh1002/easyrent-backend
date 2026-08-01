package com.zette.backend.global.config;

import com.zette.backend.global.logging.RequestLoggingFilter;
import com.zette.backend.global.security.JwtAccessDeniedHandler;
import com.zette.backend.global.security.JwtAuthenticationEntryPoint;
import com.zette.backend.global.security.JwtAuthenticationFilter;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.context.SecurityContextHolderFilter;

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
  };

  private final JwtAuthenticationFilter jwtAuthenticationFilter;
  private final JwtAuthenticationEntryPoint jwtAuthenticationEntryPoint;
  private final JwtAccessDeniedHandler jwtAccessDeniedHandler;

  @Bean
  public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
    http.csrf(AbstractHttpConfigurer::disable)
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .authorizeHttpRequests(
            auth ->
                auth.requestMatchers(PUBLIC_PATHS)
                    .permitAll()
                    .requestMatchers("/api/v1/admin/**")
                    .hasRole("ADMIN")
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
        .addFilterAfter(new RequestLoggingFilter(), SecurityContextHolderFilter.class);

    return http.build();
  }

  @Bean
  public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder();
  }
}
