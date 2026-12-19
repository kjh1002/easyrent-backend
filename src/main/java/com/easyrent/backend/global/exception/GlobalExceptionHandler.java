package com.easyrent.backend.global.exception;

import jakarta.servlet.http.HttpServletRequest;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/** 전역 예외 처리 - CustomException, Validation, 인증/인가 예외를 ErrorResponse로 변환 */
@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler {

  @ExceptionHandler(CustomException.class)
  public ResponseEntity<ErrorResponse> handleCustomException(
      CustomException e, HttpServletRequest request) {
    log.warn("CustomException: {} - {}", e.getErrorCode().getCode(), e.getMessage());

    ErrorResponse.ErrorResponseBuilder builder =
        ErrorResponse.builder()
            .error(e.getErrorCode().getCode())
            .message(e.getMessage())
            .timestamp(Instant.now());

    // CustomException의 data(Map)에 포함된 추가 필드를 ErrorResponse에 매핑
    if (e.getData() != null && e.getData() instanceof Map) {
      @SuppressWarnings("unchecked")
      Map<String, Object> data = (Map<String, Object>) e.getData();
      if (data.containsKey("retryAfter")) builder.retryAfter((Integer) data.get("retryAfter"));
      if (data.containsKey("blockReasons")) builder.blockReasons(data.get("blockReasons"));
      if (data.containsKey("expected")) builder.expected(data.get("expected"));
      if (data.containsKey("actual")) builder.actual(data.get("actual"));
      if (data.containsKey("expiredAt")) builder.expiredAt(data.get("expiredAt"));
      if (data.containsKey("minOrderAmount")) builder.minOrderAmount(data.get("minOrderAmount"));
      if (data.containsKey("currentAmount")) builder.currentAmount(data.get("currentAmount"));
      if (data.containsKey("usedAt")) builder.usedAt(data.get("usedAt"));
      if (data.containsKey("deletedAt")) builder.deletedAt(data.get("deletedAt"));
      if (data.containsKey("activeContractsCount"))
        builder.activeContractsCount(data.get("activeContractsCount"));
      if (data.containsKey("alreadyIssuedUsers"))
        builder.alreadyIssuedUsers(data.get("alreadyIssuedUsers"));
      if (data.containsKey("currentBalance")) builder.currentBalance(data.get("currentBalance"));
      if (data.containsKey("requestedAmount")) builder.requestedAmount(data.get("requestedAmount"));
    }

    return ResponseEntity.status(e.getErrorCode().getStatus()).body(builder.build());
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ErrorResponse> handleValidationException(
      MethodArgumentNotValidException e, HttpServletRequest request) {
    Map<String, String> errors = new HashMap<>();
    e.getBindingResult()
        .getAllErrors()
        .forEach(
            error -> {
              String fieldName = ((FieldError) error).getField();
              String errorMessage = error.getDefaultMessage();
              errors.put(fieldName, errorMessage);
            });

    log.warn("Validation error: {}", errors);

    ErrorResponse response =
        ErrorResponse.builder()
            .error("VALIDATION_ERROR")
            .message(errors.values().stream().findFirst().orElse("유효성 검증 실패"))
            .timestamp(Instant.now())
            .build();

    return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(response);
  }

  @ExceptionHandler(AuthenticationException.class)
  public ResponseEntity<ErrorResponse> handleAuthenticationException(
      AuthenticationException e, HttpServletRequest request) {
    log.warn("Authentication failed: {}", e.getMessage());
    ErrorResponse response =
        ErrorResponse.builder()
            .error(ErrorCode.UNAUTHORIZED.getCode())
            .message(ErrorCode.UNAUTHORIZED.getMessage())
            .timestamp(Instant.now())
            .build();
    return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(response);
  }

  @ExceptionHandler(AccessDeniedException.class)
  public ResponseEntity<ErrorResponse> handleAccessDeniedException(
      AccessDeniedException e, HttpServletRequest request) {
    log.warn("Access denied: {}", e.getMessage());
    ErrorResponse response =
        ErrorResponse.builder()
            .error(ErrorCode.FORBIDDEN.getCode())
            .message(ErrorCode.FORBIDDEN.getMessage())
            .timestamp(Instant.now())
            .build();
    return ResponseEntity.status(HttpStatus.FORBIDDEN).body(response);
  }

  @ExceptionHandler(DataIntegrityViolationException.class)
  public ResponseEntity<ErrorResponse> handleDataIntegrityViolation(
      DataIntegrityViolationException e, HttpServletRequest request) {
    String rootMessage = e.getMostSpecificCause().getMessage();
    log.warn("DataIntegrityViolation: {}", rootMessage);

    ErrorCode errorCode = resolveDuplicateErrorCode(rootMessage);
    ErrorResponse response =
        ErrorResponse.builder()
            .error(errorCode.getCode())
            .message(errorCode.getMessage())
            .timestamp(Instant.now())
            .build();
    return ResponseEntity.status(errorCode.getStatus()).body(response);
  }

  private ErrorCode resolveDuplicateErrorCode(String rootMessage) {
    if (rootMessage == null) {
      return ErrorCode.INTERNAL_SERVER_ERROR;
    }
    String lower = rootMessage.toLowerCase();
    if (lower.contains("uk_users_phone") || lower.contains("'phone'") || lower.contains(".phone")) {
      return ErrorCode.PHONE_ALREADY_EXISTS;
    }
    return ErrorCode.INTERNAL_SERVER_ERROR;
  }

  /**
   * 지원하지 않는 HTTP 메서드로 들어온 요청 → 405.
   *
   * <p>이걸 처리하지 않으면 아래 Exception 핸들러가 500 으로 응답한다. 검색엔진 크롤러가 POST 전용 경로를 GET 으로 훑고 가는 일이 흔해서, 서버 오류가
   * 아닌데도 5xx 지표와 장애 알림이 계속 발생했다.
   */
  @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
  public ResponseEntity<ErrorResponse> handleMethodNotSupported(
      HttpRequestMethodNotSupportedException e, HttpServletRequest request) {
    log.debug("Method not allowed: {} {}", request.getMethod(), request.getRequestURI());
    return ResponseEntity.status(HttpStatus.METHOD_NOT_ALLOWED)
        .body(
            ErrorResponse.builder()
                .error("METHOD_NOT_ALLOWED")
                .message("지원하지 않는 요청 방식입니다.")
                .timestamp(Instant.now())
                .build());
  }

  /**
   * 존재하지 않는 정적 리소스/경로 → 404.
   *
   * <p>Spring 6 부터 매핑되지 않은 경로는 NoResourceFoundException 으로 올라온다. 마찬가지로 500 이 아니라 404 가 맞다.
   */
  @ExceptionHandler(NoResourceFoundException.class)
  public ResponseEntity<ErrorResponse> handleNoResource(
      NoResourceFoundException e, HttpServletRequest request) {
    log.debug("No resource: {} {}", request.getMethod(), request.getRequestURI());
    return ResponseEntity.status(HttpStatus.NOT_FOUND)
        .body(
            ErrorResponse.builder()
                .error(ErrorCode.RESOURCE_NOT_FOUND.getCode())
                .message(ErrorCode.RESOURCE_NOT_FOUND.getMessage())
                .timestamp(Instant.now())
                .build());
  }

  /**
   * 요청 본문 파싱 실패(깨진 JSON·타입 불일치 등) → 400.
   *
   * <p>이걸 처리하지 않으면 아래 Exception 핸들러가 500 으로 응답한다. 클라이언트/봇이 손상된 본문을 보내면 서버 오류가 아닌데도 5xx 지표가 오염되고 장애
   * 알림이 발생한다. 405/404 와 같은 취지로, 잘못된 요청은 4xx 로 응답한다. (파싱 예외 메시지는 내부 구조를 드러낼 수 있어 응답엔 일반 메시지만.)
   */
  @ExceptionHandler({
    org.springframework.http.converter.HttpMessageNotReadableException.class,
    org.springframework.web.method.annotation.MethodArgumentTypeMismatchException.class
  })
  public ResponseEntity<ErrorResponse> handleNotReadable(Exception e, HttpServletRequest request) {
    log.debug("Malformed request body: {} {}", request.getMethod(), request.getRequestURI());
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(
            ErrorResponse.builder()
                .error("BAD_REQUEST")
                .message("요청 형식이 올바르지 않습니다.")
                .timestamp(Instant.now())
                .build());
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ErrorResponse> handleException(Exception e, HttpServletRequest request) {
    // favicon.ico 요청 에러는 무시
    if (request.getRequestURI().contains("favicon.ico")) {
      return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
    }

    // Broken pipe 에러는 클라이언트가 연결을 끊은 것이므로 무시
    String errorMessage = e.getMessage();
    if (errorMessage != null && errorMessage.contains("Broken pipe")) {
      log.debug("Client disconnected: Broken pipe");
      return null; // 응답 불필요
    }

    log.error("Unexpected error: ", e);
    ErrorResponse response =
        ErrorResponse.builder()
            .error(ErrorCode.INTERNAL_SERVER_ERROR.getCode())
            .message(ErrorCode.INTERNAL_SERVER_ERROR.getMessage())
            .timestamp(Instant.now())
            .build();
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(response);
  }
}
