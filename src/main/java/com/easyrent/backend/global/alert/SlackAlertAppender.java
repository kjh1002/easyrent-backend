package com.easyrent.backend.global.alert;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.StackTraceElementProxy;
import ch.qos.logback.core.AppenderBase;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * ERROR 로그를 슬랙 알림으로 흘려보내는 logback appender.
 *
 * <p>{@code logback-spring.xml} 의 {@code prod} 프로파일에서만 root 에 붙는다 — dev/local 에서는 존재 자체가 없다.
 *
 * <h2>무한루프 차단</h2>
 *
 * <ol>
 *   <li>로거 이름이 {@code com.easyrent.backend.global.alert} 로 시작하면 무조건 버린다. 슬랙 전송 실패 WARN 이 다시 알림이 되는
 *       고리를 끊는다.
 *   <li>{@link SlackNotifier#isDispatching()} 이 true(발송 스레드)면 버린다. 발송 경로에서 라이브러리가 ERROR 를 뱉어도 재진입하지
 *       않는다.
 *   <li>{@link AlertThrottle} 이 시그니처(예외클래스+발생클래스)별로 억제한다.
 * </ol>
 *
 * <p>appender 는 로깅 경로 안에서 실행되므로 <b>어떤 예외도 밖으로 던지지 않는다</b>. 알림 때문에 로그가 유실되면 안 된다.
 */
public class SlackAlertAppender extends AppenderBase<ILoggingEvent> {

  /** 이 패키지에서 나온 로그 이벤트는 알림으로 만들지 않는다(루프 차단). */
  private static final String ALERT_PACKAGE = "com.easyrent.backend.global.alert";

  /** 슬랙 메시지 길이 제한 때문에 스택은 앞 3줄만. 원본은 로그 파일에 온전히 남아 있다. */
  private static final int STACK_LINES = 3;

  private static final String TARGET_REDIS = "redis";
  private static final String TARGET_DB = "db";

  @Override
  protected void append(ILoggingEvent event) {
    try {
      if (event == null || !event.getLevel().isGreaterOrEqual(Level.ERROR)) {
        return;
      }
      String loggerName = event.getLoggerName() == null ? "-" : event.getLoggerName();
      if (loggerName.startsWith(ALERT_PACKAGE)) {
        return;
      }
      SlackNotifier notifier = SlackNotifier.instance();
      if (notifier == null || SlackNotifier.isDispatching() || !notifier.isEnabled()) {
        return;
      }

      IThrowableProxy throwable = event.getThrowableProxy();
      String message = safeMessage(event);
      String connectionTarget = detectConnectionFailure(message, throwable);

      Map<String, String> context = new LinkedHashMap<>();
      context.put("logger", shortLogger(loggerName));
      String traceId = event.getMDCPropertyMap().get("traceId");
      if (traceId != null && !traceId.isBlank()) {
        context.put("traceId", traceId);
      }
      String clientIp = event.getMDCPropertyMap().get("clientIp");
      if (clientIp != null && !clientIp.isBlank()) {
        context.put("clientIp", AlertSanitizer.maskIp(clientIp));
      }

      if (connectionTarget != null) {
        context.put("대상", connectionTarget);
        notifier.send(
            AlertLevel.CRITICAL,
            "DB/Redis 연결 실패",
            buildBody(message, throwable),
            context,
            "conn:" + connectionTarget);
        return;
      }

      notifier.send(
          AlertLevel.CRITICAL,
          "애플리케이션 에러",
          buildBody(message, throwable),
          context,
          signature(loggerName, throwable, message));
    } catch (Exception ignored) {
      // 로깅 경로에서 예외를 던지면 원래 로그까지 잃는다. 무조건 삼킨다.
    }
  }

  /** 본문: 정제된 메시지 + (예외가 있으면) 예외 클래스/메시지 + 스택 앞 3줄. */
  private String buildBody(String message, IThrowableProxy throwable) {
    StringBuilder body = new StringBuilder(message);
    if (throwable == null) {
      return body.toString();
    }
    body.append('\n')
        .append(throwable.getClassName())
        .append(": ")
        .append(AlertSanitizer.text(throwable.getMessage()));

    StackTraceElementProxy[] stack = throwable.getStackTraceElementProxyArray();
    if (stack != null) {
      int limit = Math.min(STACK_LINES, stack.length);
      for (int i = 0; i < limit; i++) {
        body.append("\n  at ").append(stack[i].getSTEAsString());
      }
      if (stack.length > limit) {
        body.append("\n  … ").append(stack.length - limit).append(" more (전체 스택은 로그 파일 참고)");
      }
    }
    return body.toString();
  }

  /** 억제 키 = 예외클래스 + 발생클래스(로거). 예외가 없으면 로거 + 메시지 앞머리. */
  private String signature(String loggerName, IThrowableProxy throwable, String message) {
    if (throwable != null) {
      return "error:" + throwable.getClassName() + "@" + loggerName;
    }
    String head = message.length() > 60 ? message.substring(0, 60) : message;
    return "error:" + loggerName + "@" + head;
  }

  /**
   * DB/Redis 연결 실패 판별. 예외 체인 전체와 로그 메시지를 함께 본다 — 드라이버/커넥션풀이 원인 예외를 감싸 던지는 경우가 많다.
   *
   * @return {@code redis} / {@code db} / 해당 없으면 null
   */
  private String detectConnectionFailure(String message, IThrowableProxy throwable) {
    String target = matchConnectionPattern(message);
    if (target != null) {
      return target;
    }
    int depth = 0;
    for (IThrowableProxy current = throwable; current != null && depth < 10; depth++) {
      target = matchConnectionPattern(current.getClassName());
      if (target != null) {
        return target;
      }
      target = matchConnectionPattern(current.getMessage());
      if (target != null) {
        return target;
      }
      current = current.getCause();
    }
    return null;
  }

  private String matchConnectionPattern(String value) {
    if (value == null || value.isEmpty()) {
      return null;
    }
    if (value.contains("RedisConnectionException")
        || value.contains("RedisConnectionFailureException")
        || value.contains("RedisConnectionFailure")) {
      return TARGET_REDIS;
    }
    if (value.contains("CannotGetJdbcConnection") || value.contains("Communications link")) {
      return TARGET_DB;
    }
    return null;
  }

  /** 예외 메시지에 PII 가 섞일 수 있으므로 항상 정제해서 쓴다. */
  private String safeMessage(ILoggingEvent event) {
    try {
      return AlertSanitizer.text(event.getFormattedMessage());
    } catch (Exception e) {
      return "-";
    }
  }

  /**
   * com.easyrent.backend.domain.v1.payment.service.PaymentService → …payment.service.PaymentService
   */
  private String shortLogger(String loggerName) {
    int lastDot = loggerName.lastIndexOf('.');
    if (lastDot < 0) {
      return loggerName;
    }
    int prevDot = loggerName.lastIndexOf('.', lastDot - 1);
    int start = loggerName.lastIndexOf('.', prevDot - 1);
    return start > 0 ? "…" + loggerName.substring(start) : loggerName;
  }
}
