package com.easyrent.backend.global.security;

import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.exception.ErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;

/**
 * 미인증 요청에 대해 401과 WWW-Authenticate 헤더를 반환한다. - 만료된 토큰: error="invalid_token" + TOKEN_EXPIRED 코드 -
 * 무효 토큰/토큰 없음: error="invalid_token" + INVALID_TOKEN/UNAUTHORIZED 코드
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationEntryPoint implements AuthenticationEntryPoint {

  private final ObjectMapper objectMapper;

  @Override
  public void commence(
      HttpServletRequest request,
      HttpServletResponse response,
      AuthenticationException authException)
      throws IOException {

    Object authError = request.getAttribute(JwtAuthenticationFilter.AUTH_ERROR_ATTRIBUTE);

    ErrorCode errorCode;
    String wwwAuthenticate;
    if (JwtAuthenticationFilter.AUTH_ERROR_EXPIRED.equals(authError)) {
      errorCode = ErrorCode.TOKEN_EXPIRED;
      wwwAuthenticate =
          "Bearer error=\"invalid_token\", error_description=\"The access token expired\"";
    } else if (JwtAuthenticationFilter.AUTH_ERROR_INVALID.equals(authError)) {
      errorCode = ErrorCode.INVALID_TOKEN;
      wwwAuthenticate = "Bearer error=\"invalid_token\"";
    } else {
      errorCode = ErrorCode.UNAUTHORIZED;
      wwwAuthenticate = "Bearer";
    }

    log.debug(
        "Authentication failed: uri={}, reason={}, exception={}",
        request.getRequestURI(),
        authError,
        authException.getMessage());

    ErrorResponse body =
        ErrorResponse.builder()
            .error(errorCode.getCode())
            .message(errorCode.getMessage())
            .timestamp(Instant.now())
            .build();

    response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
    response.setHeader("WWW-Authenticate", wwwAuthenticate);
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
    response.getWriter().write(objectMapper.writeValueAsString(body));
  }
}
