package com.easyrent.backend.global.logging;

import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import ch.qos.logback.core.LayoutBase;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;
import java.util.Set;

/**
 * 파일 appender 전용 JSON Lines 레이아웃 — 이벤트 1건당 JSON 오브젝트 1줄.
 *
 * <p>외부 인코더 라이브러리(logstash-logback-encoder) 의존성을 추가하지 않기 위해 직접 구현한다. 문자열은 모두 JSON 규격대로 이스케이프하므로
 * 메시지에 따옴표/개행/제어문자가 들어가도 한 줄 = 한 JSON 이 깨지지 않는다.
 *
 * <p>필드: timestamp(ISO-8601), level, logger, thread, message, traceId, stackTrace(예외 있을 때만) + MDC 에
 * 담긴 나머지 키(clientIp, userAgent, eventType, actor ...)를 최상위 필드로 그대로 노출.
 */
public class JsonLinesLayout extends LayoutBase<ILoggingEvent> {

  private static final DateTimeFormatter TIMESTAMP_FORMAT =
      DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSXXX").withZone(ZoneId.systemDefault());

  /** 스택트레이스 1건이 로그 파일을 통째로 먹지 않도록 상한. */
  private static final int MAX_STACK_TRACE_CHARS = 20_000;

  /** MDC 키 — 요청 단위 추적 ID. {@link RequestLoggingFilter} 가 채운다. */
  private static final String MDC_TRACE_ID = "traceId";

  /** 이미 고정 필드로 출력하는 키 — MDC 확장에서 중복 출력하지 않는다. */
  private static final Set<String> RESERVED_KEYS =
      Set.of("timestamp", "level", "logger", "thread", "message", "traceId", "stackTrace");

  /** 숫자로 출력할 MDC 키 — 따옴표 없이 내보내 status>=500 같은 수치 필터가 바로 되게 한다. */
  private static final Set<String> NUMERIC_KEYS = Set.of("status", "durationMs");

  @Override
  public String getContentType() {
    return "application/json";
  }

  @Override
  public String doLayout(ILoggingEvent event) {
    StringBuilder sb = new StringBuilder(512);
    sb.append('{');
    appendField(
        sb, "timestamp", TIMESTAMP_FORMAT.format(Instant.ofEpochMilli(event.getTimeStamp())));
    sb.append(',');
    appendField(sb, "level", event.getLevel() == null ? "" : event.getLevel().toString());
    sb.append(',');
    appendField(sb, "logger", event.getLoggerName());
    sb.append(',');
    appendField(sb, "thread", event.getThreadName());
    sb.append(',');
    appendField(sb, "message", event.getFormattedMessage());
    sb.append(',');
    appendField(sb, "traceId", traceId(event));

    Map<String, String> mdc = event.getMDCPropertyMap();
    if (mdc != null) {
      for (Map.Entry<String, String> entry : mdc.entrySet()) {
        String key = entry.getKey();
        if (key == null || key.isBlank() || RESERVED_KEYS.contains(key)) {
          continue;
        }
        sb.append(',');
        if (NUMERIC_KEYS.contains(key) && isInteger(entry.getValue())) {
          appendNumericField(sb, key, entry.getValue());
        } else {
          appendField(sb, key, entry.getValue());
        }
      }
    }

    IThrowableProxy throwable = event.getThrowableProxy();
    if (throwable != null) {
      sb.append(',');
      appendField(sb, "stackTrace", truncate(ThrowableProxyUtil.asString(throwable)));
    }
    sb.append('}').append('\n');
    return sb.toString();
  }

  private String traceId(ILoggingEvent event) {
    Map<String, String> mdc = event.getMDCPropertyMap();
    if (mdc == null) {
      return "-";
    }
    String value = mdc.get(MDC_TRACE_ID);
    return (value == null || value.isBlank()) ? "-" : value;
  }

  private String truncate(String value) {
    if (value == null) {
      return "";
    }
    return value.length() <= MAX_STACK_TRACE_CHARS
        ? value
        : value.substring(0, MAX_STACK_TRACE_CHARS) + "...(truncated)";
  }

  /** "status": 500 처럼 값을 따옴표 없이(숫자로) 출력. */
  private void appendNumericField(StringBuilder sb, String name, String value) {
    sb.append('"');
    escape(sb, name);
    sb.append("\":").append(value);
  }

  /** 부호 있는 정수 문자열인지(따옴표 없이 내보내도 안전한지) 검사. */
  private boolean isInteger(String value) {
    if (value == null || value.isEmpty()) {
      return false;
    }
    int start = (value.charAt(0) == '-') ? 1 : 0;
    if (start == value.length()) {
      return false;
    }
    for (int i = start; i < value.length(); i++) {
      if (!Character.isDigit(value.charAt(i))) {
        return false;
      }
    }
    return true;
  }

  private void appendField(StringBuilder sb, String name, String value) {
    sb.append('"');
    escape(sb, name);
    sb.append('"').append(':').append('"');
    escape(sb, value);
    sb.append('"');
  }

  /** JSON 문자열 이스케이프 (RFC 8259). null 은 빈 문자열로 취급. */
  private void escape(StringBuilder sb, String value) {
    if (value == null) {
      return;
    }
    for (int i = 0; i < value.length(); i++) {
      char c = value.charAt(i);
      switch (c) {
        case '"' -> sb.append("\\\"");
        case '\\' -> sb.append("\\\\");
        case '\n' -> sb.append("\\n");
        case '\r' -> sb.append("\\r");
        case '\t' -> sb.append("\\t");
        case '\b' -> sb.append("\\b");
        case '\f' -> sb.append("\\f");
        default -> {
          if (c < 0x20) {
            sb.append(String.format("\\u%04x", (int) c));
          } else {
            sb.append(c);
          }
        }
      }
    }
  }
}
