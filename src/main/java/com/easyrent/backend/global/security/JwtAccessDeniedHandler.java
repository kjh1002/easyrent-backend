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
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

/** 인증은 되었으나 권한이 부족할 때 403 + ErrorResponse JSON을 반환한다. */
@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAccessDeniedHandler implements AccessDeniedHandler {

  private final ObjectMapper objectMapper;

  @Override
  public void handle(
      HttpServletRequest request,
      HttpServletResponse response,
      AccessDeniedException accessDeniedException)
      throws IOException {

    log.debug(
        "Access denied: uri={}, reason={}",
        request.getRequestURI(),
        accessDeniedException.getMessage());

    ErrorResponse body =
        ErrorResponse.builder()
            .error(ErrorCode.FORBIDDEN.getCode())
            .message(ErrorCode.FORBIDDEN.getMessage())
            .timestamp(Instant.now())
            .build();

    response.setStatus(HttpServletResponse.SC_FORBIDDEN);
    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
    response.getWriter().write(objectMapper.writeValueAsString(body));
  }
}
