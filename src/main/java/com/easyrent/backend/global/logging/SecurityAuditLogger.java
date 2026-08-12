package com.easyrent.backend.global.logging;

import com.easyrent.backend.global.security.AdminPrincipal;
import com.easyrent.backend.global.security.UserPrincipal;
import java.util.LinkedHashMap;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * 보안/감사 이벤트 전용 로거. {@code SECURITY} 로거로 나가며 logback 설정에 의해 별도 파일({@code security.jsonl})에 기록된다.
 *
 * <p>목적은 사후 증거 보존이다 — 내부자의 PII 열람, 관리자 계정/권한 변경, 금전에 영향을 주는 액션을 애플리케이션 로그와 분리해 남긴다.
 *
 * <p>각 이벤트는 {@code eventType, actor, targetType, targetId, clientIp, userAgent, traceId, result} 를
 * MDC 에 실어 기록하므로 {@link JsonLinesLayout} 이 이를 JSON 최상위 필드로 뽑아낸다.
 *
 * <p><b>PII 금지</b>: 값(전화·계좌·이름)이 아니라 식별자만 넣는다. 부득이하면 {@code MaskingUtil} 로 마스킹한 값을 넣는다.
 */
@Component
public class SecurityAuditLogger {

  public static final String LOGGER_NAME = "SECURITY";

  public static final String RESULT_SUCCESS = "SUCCESS";
  public static final String RESULT_FAILURE = "FAILURE";
  public static final String RESULT_BLOCKED = "BLOCKED";

  private static final Logger log = LoggerFactory.getLogger(LOGGER_NAME);

  private static final String[] BASE_KEYS = {
    "eventType", "actor", "targetType", "targetId", "clientIp", "userAgent", "traceId", "result"
  };

  /** 이벤트 기록. actor 가 null 이면 SecurityContext 에서 현재 관리자/회원 식별자를 추론한다. */
  public void event(
      String eventType, String actor, String targetType, Object targetId, String result) {
    event(eventType, actor, targetType, targetId, result, null);
  }

  /**
   * 이벤트 기록 (부가 필드 포함).
   *
   * @param extra 추가 필드. 값에 평문 PII 를 넣지 말 것.
   */
  public void event(
      String eventType,
      String actor,
      String targetType,
      Object targetId,
      String result,
      Map<String, String> extra) {

    Map<String, String> fields = new LinkedHashMap<>();
    fields.put("eventType", nullSafe(eventType));
    fields.put("actor", actor != null && !actor.isBlank() ? actor : currentActor());
    fields.put("targetType", nullSafe(targetType));
    fields.put("targetId", targetId == null ? "-" : String.valueOf(targetId));
    fields.put("clientIp", mdcOrDash("clientIp"));
    fields.put("userAgent", mdcOrDash("userAgent"));
    fields.put("traceId", mdcOrDash(RequestLoggingFilter.MDC_TRACE_ID));
    fields.put("result", nullSafe(result));
    if (extra != null) {
      for (Map.Entry<String, String> e : extra.entrySet()) {
        if (e.getKey() != null && !isBaseKey(e.getKey())) {
          fields.put(e.getKey(), e.getValue() == null ? "-" : e.getValue());
        }
      }
    }

    // 콘솔/grep 가독성을 위해 메시지에도 같은 내용을 key=value 로 담는다(JSON 필드와 중복이지만 의도적).
    StringBuilder message = new StringBuilder("security_event");
    for (Map.Entry<String, String> e : fields.entrySet()) {
      message.append(' ').append(e.getKey()).append('=').append(e.getValue());
    }

    Map<String, String> previous = new LinkedHashMap<>();
    try {
      for (Map.Entry<String, String> e : fields.entrySet()) {
        previous.put(e.getKey(), MDC.get(e.getKey()));
        MDC.put(e.getKey(), e.getValue());
      }
      log.info(message.toString());
    } finally {
      for (Map.Entry<String, String> e : previous.entrySet()) {
        if (e.getValue() == null) {
          MDC.remove(e.getKey());
        } else {
          MDC.put(e.getKey(), e.getValue());
        }
      }
    }
  }

  /** SecurityContext 기준 현재 행위자. 관리자는 username, 회원은 userId, 없으면 {@code -}. */
  public static String currentActor() {
    try {
      Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
      if (authentication == null || !authentication.isAuthenticated()) {
        return "-";
      }
      Object principal = authentication.getPrincipal();
      if (principal instanceof AdminPrincipal admin) {
        return admin.getUsername();
      }
      if (principal instanceof UserPrincipal user) {
        return String.valueOf(user.getId());
      }
      return "-";
    } catch (Exception e) {
      return "-";
    }
  }

  private static boolean isBaseKey(String key) {
    for (String base : BASE_KEYS) {
      if (base.equals(key)) {
        return true;
      }
    }
    return false;
  }

  private static String mdcOrDash(String key) {
    String value = MDC.get(key);
    return (value == null || value.isBlank()) ? "-" : value;
  }

  private static String nullSafe(String value) {
    return (value == null || value.isBlank()) ? "-" : value;
  }
}
