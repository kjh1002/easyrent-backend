package com.easyrent.backend.global.logging;

import com.easyrent.backend.global.alert.AlertLevel;
import com.easyrent.backend.global.alert.SlackNotifier;
import com.easyrent.backend.global.security.AdminPrincipal;
import com.easyrent.backend.global.security.UserPrincipal;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 모든 HTTP 요청을 1줄로 요약 기록하는 액세스 로그 필터.
 *
 * <p>요청마다 8자리 traceId 를 만들어 MDC 에 넣으므로, 같은 요청에서 발생한 애플리케이션 로그를 traceId 로 묶어 추적할 수 있다.
 *
 * <p>PII 보호: 경로(URI)만 남기고 쿼리스트링·요청/응답 바디는 절대 기록하지 않는다. 사용자 식별도 식별자(userId / admin username)까지만 남긴다.
 *
 * <p>SecurityContext 는 Spring Security 필터 체인을 벗어나면 비워지므로, 이 필터는 {@code SecurityContextHolderFilter}
 * 바로 뒤(= 체인 안쪽)에 등록한다. {@link com.easyrent.backend.global.config.SecurityConfig} 참고.
 */
public class RequestLoggingFilter extends OncePerRequestFilter {

  /** MDC 키 — logback 패턴/JSON 레이아웃에서 참조한다. */
  public static final String MDC_TRACE_ID = "traceId";

  /** MDC 키 — 보안 이벤트에서도 재사용한다({@link SecurityAuditLogger}). */
  public static final String MDC_CLIENT_IP = "clientIp";

  public static final String MDC_USER_AGENT = "userAgent";

  private static final Logger log = LoggerFactory.getLogger("easyrent.access");

  /** 이 시간(ms) 이상 걸린 요청은 WARN 으로 승격. */
  private static final long SLOW_REQUEST_MS = 3_000L;

  private static final int USER_AGENT_MAX_LENGTH = 80;

  /** 헬스체크/정적 리소스/문서 — 액세스 로그에서 제외(노이즈). */
  private static final String[] EXCLUDED_PREFIXES = {
    "/actuator",
    "/health",
    "/healthz",
    "/ping",
    "/favicon.ico",
    "/static/",
    "/assets/",
    "/css/",
    "/js/",
    "/images/",
    "/webjars/",
    "/swagger-ui",
    "/api-docs"
  };

  /** 5xx 알림 발송기. 스프링 빈이 아닌 필터라 생성자로 주입받는다({@code SecurityConfig}). null 이면 알림 없이 로깅만 한다. */
  private final SlackNotifier slackNotifier;

  public RequestLoggingFilter() {
    this(null);
  }

  public RequestLoggingFilter(SlackNotifier slackNotifier) {
    this.slackNotifier = slackNotifier;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
      throws ServletException, IOException {

    String traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
    String clientIp = clientIp(request);
    String userAgent = shortUserAgent(request.getHeader("User-Agent"));
    MDC.put(MDC_TRACE_ID, traceId);
    MDC.put(MDC_CLIENT_IP, clientIp);
    MDC.put(MDC_USER_AGENT, userAgent);
    long startedAt = System.currentTimeMillis();

    try {
      filterChain.doFilter(request, response);
    } finally {
      try {
        long durationMs = System.currentTimeMillis() - startedAt;
        String path = request.getRequestURI();
        if (!isExcluded(path)) {
          int status = response.getStatus();
          String method = request.getMethod();
          String userId = currentUser();
          // 조회·그래프·알림에 쓰이도록 요청 속성을 '개별 JSON 필드'로 올린다
          // (JsonLinesLayout 이 MDC 를 최상위 필드로 출력). status/durationMs 는 숫자 필드로
          // 나가 status>=500, durationMs>1000 같은 필터가 문자열 파싱 없이 바로 된다.
          MDC.put("method", method);
          MDC.put("path", path);
          MDC.put("status", Integer.toString(status));
          MDC.put("durationMs", Long.toString(durationMs));
          MDC.put("userId", userId);
          try {
            // message 는 사람이 한눈에 읽는 요약만. 구조화 값은 위 필드로 조회한다.
            String line = "{} {} -> {} ({}ms)";
            Object[] args = {method, path, status, durationMs};
            if (status >= 500 || durationMs >= SLOW_REQUEST_MS) {
              log.warn(line, args);
            } else {
              log.info(line, args);
            }
          } finally {
            MDC.remove("method");
            MDC.remove("path");
            MDC.remove("status");
            MDC.remove("durationMs");
            MDC.remove("userId");
          }
          if (status >= 500) {
            notifyServerError(method, path, status, durationMs, clientIp, traceId);
          }
        }
      } finally {
        MDC.remove(MDC_TRACE_ID);
        MDC.remove(MDC_CLIENT_IP);
        MDC.remove(MDC_USER_AGENT);
      }
    }
  }

  /**
   * 5xx 응답 슬랙 알림. 억제 키는 경로+상태라 같은 엔드포인트의 연속 실패는 1건으로 묶인다.
   *
   * <p>본문에 쿼리스트링·바디는 넣지 않는다(액세스 로그와 동일한 PII 원칙). IP 는 마스킹한다.
   */
  private void notifyServerError(
      String method, String path, int status, long durationMs, String clientIp, String traceId) {
    SlackNotifier notifier = slackNotifier;
    if (notifier == null || !notifier.isEnabled()) {
      return;
    }
    try {
      Map<String, String> context = new LinkedHashMap<>();
      context.put("traceId", traceId);
      context.put("경로", method + " " + path);
      context.put("상태", String.valueOf(status));
      context.put("소요", durationMs + "ms");
      context.put("clientIp", com.easyrent.backend.global.alert.AlertSanitizer.maskIp(clientIp));
      notifier.send(
          AlertLevel.WARN,
          "5xx 응답",
          method + " " + path + " → " + status + " (" + durationMs + "ms)",
          context,
          "http5xx:" + path + ":" + status);
    } catch (Exception ignored) {
      // 알림 실패가 요청 처리에 영향을 주면 안 된다.
    }
  }

  private boolean isExcluded(String path) {
    if (path == null) {
      return true;
    }
    for (String prefix : EXCLUDED_PREFIXES) {
      if (path.startsWith(prefix)) {
        return true;
      }
    }
    return false;
  }

  /** 인증 주체 식별자. 회원은 userId, 관리자는 {@code admin:{username}}, 미인증은 {@code -}. */
  private String currentUser() {
    try {
      Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
      if (authentication == null || !authentication.isAuthenticated()) {
        return "-";
      }
      Object principal = authentication.getPrincipal();
      if (principal instanceof AdminPrincipal admin) {
        return "admin:" + admin.getUsername();
      }
      if (principal instanceof UserPrincipal user) {
        return String.valueOf(user.getId());
      }
      return "-";
    } catch (Exception e) {
      return "-";
    }
  }

  /** LB(nginx) 뒤에 있으므로 X-Forwarded-For 의 첫 홉을 우선 사용. */
  private String clientIp(HttpServletRequest request) {
    String forwarded = request.getHeader("X-Forwarded-For");
    if (forwarded != null && !forwarded.isBlank()) {
      int comma = forwarded.indexOf(',');
      String first = (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
      if (!first.isEmpty()) {
        return first;
      }
    }
    String realIp = request.getHeader("X-Real-IP");
    if (realIp != null && !realIp.isBlank()) {
      return realIp.trim();
    }
    String remote = request.getRemoteAddr();
    return remote == null ? "-" : remote;
  }

  private String shortUserAgent(String userAgent) {
    if (userAgent == null || userAgent.isBlank()) {
      return "-";
    }
    String trimmed = userAgent.trim();
    return trimmed.length() <= USER_AGENT_MAX_LENGTH
        ? trimmed
        : trimmed.substring(0, USER_AGENT_MAX_LENGTH);
  }
}
