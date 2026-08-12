package com.easyrent.backend.global.alert;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 슬랙 인커밍 웹훅 발송기. 장애를 "즉시 인지"하는 것이 유일한 목적이다.
 *
 * <h2>안전 원칙</h2>
 *
 * <ul>
 *   <li><b>완전 비활성 가능</b> — {@code alert.slack.webhook-url} 이 비어 있으면(로컬/개발) 아무 것도 하지 않는다. 오발송 방지.
 *   <li><b>요청 경로를 막지 않는다</b> — 모든 발송은 전용 스레드풀에서 비동기로 처리하고, 큐가 차면 알림을 버린다(호출 스레드에서 실행하지 않는다). 알림이
 *       밀린다고 결제/로그인 응답이 느려지면 본말전도다.
 *   <li><b>예외 격리</b> — 발송 실패는 WARN 로그만 남기고 삼킨다.
 *   <li><b>무한루프 차단</b> — 아래 참고.
 * </ul>
 *
 * <h2>알림 → 로그 → 알림 무한루프 차단(3중)</h2>
 *
 * <ol>
 *   <li>이 패키지({@code com.easyrent.backend.global.alert})의 로거 이벤트는 {@link SlackAlertAppender} 가 무조건
 *       버린다. 발송 실패 WARN/ERROR 이 다시 알림이 되지 않는다.
 *   <li>{@link #isDispatching()} — 발송 스레드에서 실행 중임을 표시하는 ThreadLocal. 발송 경로에서 (라이브러리 등이) 무엇을 로깅하든
 *       재진입을 막는다.
 *   <li>{@link AlertThrottle} 억제 — 같은 시그니처는 창당 1건. 루프가 생기더라도 발송량이 폭주하지 않는다.
 * </ol>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SlackNotifier {

  private static final DateTimeFormatter TIMESTAMP =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

  /** 슬랙 section 블록 텍스트 상한(3000)보다 넉넉히 낮춰 잡는다. */
  private static final int SECTION_MAX = 2_800;

  /** 상세 본문 상한 — 스택 3줄 + 메시지면 충분하다. */
  private static final int BODY_MAX = 1_200;

  private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(5);

  /** 실패 시 재시도 1회 = 총 2회 시도. */
  private static final int MAX_ATTEMPTS = 2;

  /** 큐 상한. 넘치면 버린다(DiscardPolicy) — 알림은 유실돼도 되지만 서비스가 느려지면 안 된다. */
  private static final int QUEUE_CAPACITY = 500;

  /** 발송 경로 재진입 방지 플래그. static 인 이유는 logback appender(스프링 빈이 아님)에서도 봐야 하기 때문이다. */
  private static final ThreadLocal<Boolean> DISPATCHING = new ThreadLocal<>();

  /** logback appender / 스프링 컨텍스트 밖에서 접근하기 위한 홀더. */
  private static volatile SlackNotifier instance;

  private final AlertThrottle alertThrottle;
  private final ObjectMapper objectMapper = new ObjectMapper();

  @Value("${alert.slack.webhook-url:}")
  private String webhookUrl;

  @Value("${alert.slack.enabled:true}")
  private boolean enabled;

  @Value("${alert.throttle-seconds:300}")
  private long throttleSeconds;

  @Value("${log.node-name:}")
  private String nodeName;

  private HttpClient httpClient;
  private ThreadPoolExecutor executor;
  private String resolvedNode;

  @PostConstruct
  void init() {
    this.resolvedNode = resolveNodeName();
    this.httpClient = HttpClient.newBuilder().connectTimeout(HTTP_TIMEOUT).build();

    ThreadFactory threadFactory =
        new ThreadFactory() {
          private final AtomicInteger seq = new AtomicInteger();

          @Override
          public Thread newThread(Runnable runnable) {
            Thread thread = new Thread(runnable, "slack-alert-" + seq.incrementAndGet());
            // 데몬으로 두어 종료를 붙잡지 않는다.
            thread.setDaemon(true);
            return thread;
          }
        };
    this.executor =
        new ThreadPoolExecutor(
            1,
            2,
            60L,
            TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(QUEUE_CAPACITY),
            threadFactory,
            new ThreadPoolExecutor.DiscardPolicy());

    instance = this;
    if (!isEnabled()) {
      log.info("[Alert] 슬랙 알림 비활성 — webhook 미설정 또는 alert.slack.enabled=false");
    } else {
      log.info("[Alert] 슬랙 알림 활성 node={} throttleSeconds={}", resolvedNode, throttleSeconds);
    }
  }

  @PreDestroy
  void shutdown() {
    instance = null;
    if (executor != null) {
      executor.shutdownNow();
    }
  }

  /** logback appender 등 DI 를 받을 수 없는 지점에서 사용. 컨텍스트 준비 전이면 null. */
  public static SlackNotifier instance() {
    return instance;
  }

  /** 현재 스레드가 알림 발송 경로인지 — 재진입(무한루프) 차단용. */
  public static boolean isDispatching() {
    return Boolean.TRUE.equals(DISPATCHING.get());
  }

  /** 웹훅이 설정돼 있고 스위치가 켜져 있는지. 꺼져 있으면 모든 send 는 즉시 no-op. */
  public boolean isEnabled() {
    return enabled && webhookUrl != null && !webhookUrl.isBlank();
  }

  /** be1/be2 등 노드 식별자. */
  public String node() {
    return resolvedNode == null ? resolveNodeName() : resolvedNode;
  }

  /**
   * 알림 발송(기본 억제 창 적용, 억제 키는 제목).
   *
   * @param context 회색 컨텍스트 줄에 들어갈 부가 정보. <b>PII 금지</b> — 식별자만 넣을 것.
   */
  public void send(AlertLevel level, String title, String body, Map<String, String> context) {
    send(level, title, body, context, title);
  }

  /**
   * 알림 발송(억제 키 지정).
   *
   * @param signature 억제 키. 같은 시그니처는 억제 창당 1건만 나간다.
   */
  public void send(
      AlertLevel level, String title, String body, Map<String, String> context, String signature) {
    send(level, title, body, context, signature, throttleSeconds);
  }

  /**
   * 알림 발송(억제 창 길이까지 지정). 디스크 경고처럼 "하루 1회"가 필요한 알림에서 사용.
   *
   * @param windowSeconds 억제 창(초)
   */
  public void send(
      AlertLevel level,
      String title,
      String body,
      Map<String, String> context,
      String signature,
      long windowSeconds) {
    if (!isEnabled() || isDispatching()) {
      return;
    }
    try {
      String key = level.name() + '|' + (isBlank(signature) ? title : signature);
      AlertThrottle.Decision decision = alertThrottle.evaluate(key, level, title, windowSeconds);
      if (!decision.allow()) {
        return;
      }
      dispatch(level, title, body, mergeContext(context, 1L));
    } catch (Exception e) {
      log.warn("[Alert] 알림 준비 실패 title={}: {}", title, e.getMessage());
    }
  }

  /**
   * 억제를 건너뛰고 즉시 발송. 관리자 테스트 엔드포인트 전용 — 일반 트리거에서는 쓰지 말 것.
   *
   * @return 발송 큐에 실렸으면 true, 비활성이면 false
   */
  public boolean sendNow(AlertLevel level, String title, String body, Map<String, String> context) {
    if (!isEnabled() || isDispatching()) {
      return false;
    }
    try {
      dispatch(level, title, body, mergeContext(context, 1L));
      return true;
    } catch (Exception e) {
      log.warn("[Alert] 즉시 발송 실패 title={}: {}", title, e.getMessage());
      return false;
    }
  }

  /**
   * 닫힌 억제 창의 요약을 발송한다.
   *
   * <p>30초마다 돌면서 만료된 창을 훑는다. 억제 창(기본 5분)보다 충분히 짧아 요약이 늦게 나가지 않는다.
   */
  @Scheduled(fixedDelay = 30_000L, initialDelay = 30_000L)
  public void flushSuppressedSummaries() {
    if (!isEnabled()) {
      return;
    }
    try {
      List<AlertThrottle.Summary> summaries = alertThrottle.drainExpired();
      for (AlertThrottle.Summary summary : summaries) {
        long minutes = Math.max(1L, summary.windowSeconds() / 60L);
        dispatch(
            summary.level(),
            summary.title() + " (반복 요약)",
            "지난 " + minutes + "분간 " + summary.count() + "회 더 발생했습니다.",
            mergeContext(Map.of("suppressed", String.valueOf(summary.count())), summary.count()));
      }
    } catch (Exception e) {
      log.warn("[Alert] 억제 요약 발송 실패: {}", e.getMessage());
    }
  }

  // ── 내부 ─────────────────────────────────────────────────────────────────────

  /** 호출 스레드의 MDC(traceId 등)를 붙이고 시각을 찍는다. 실제 전송은 별도 스레드에서 한다. */
  private Map<String, String> mergeContext(Map<String, String> context, long occurrences) {
    Map<String, String> merged = new LinkedHashMap<>();
    String traceId = MDC.get("traceId");
    if (traceId != null && !traceId.isBlank()) {
      merged.put("traceId", traceId);
    }
    String clientIp = MDC.get("clientIp");
    if (clientIp != null && !clientIp.isBlank()) {
      // PII: 원본 IP 는 넣지 않는다.
      merged.put("clientIp", AlertSanitizer.maskIp(clientIp));
    }
    if (context != null) {
      for (Map.Entry<String, String> entry : context.entrySet()) {
        if (entry.getKey() == null) {
          continue;
        }
        // 컨텍스트는 식별자 전용(호출자가 PII 를 넣지 않을 책임) — 숫자를 보존해야 결제ID/계약ID 추적이 된다.
        merged.put(entry.getKey(), AlertSanitizer.identifier(entry.getValue(), 120));
      }
    }
    merged.put("발생", occurrences + "회");
    merged.put("시각", LocalDateTime.now().format(TIMESTAMP));
    return merged;
  }

  private void dispatch(AlertLevel level, String title, String body, Map<String, String> context) {
    String payload = buildPayload(level, title, body, context);
    executor.execute(
        () -> {
          DISPATCHING.set(Boolean.TRUE);
          try {
            post(payload);
          } catch (Exception e) {
            // 여기서 죽으면 스레드풀 스레드가 사라지므로 무조건 삼킨다.
            log.warn("[Alert] 슬랙 발송 중 예외: {}", e.getMessage());
          } finally {
            DISPATCHING.remove();
          }
        });
  }

  /** 5초 타임아웃, 실패 시 1회 재시도. 두 번 다 실패하면 포기하고 WARN 만 남긴다. */
  private void post(String payload) {
    for (int attempt = 1; attempt <= MAX_ATTEMPTS; attempt++) {
      try {
        HttpRequest request =
            HttpRequest.newBuilder(URI.create(webhookUrl.trim()))
                .timeout(HTTP_TIMEOUT)
                .header("Content-Type", "application/json; charset=utf-8")
                .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response =
            httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        if (response.statusCode() / 100 == 2) {
          return;
        }
        log.warn(
            "[Alert] 슬랙 응답 오류 status={} attempt={}/{}",
            response.statusCode(),
            attempt,
            MAX_ATTEMPTS);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        return;
      } catch (Exception e) {
        log.warn("[Alert] 슬랙 전송 실패 attempt={}/{}: {}", attempt, MAX_ATTEMPTS, e.getMessage());
      }
    }
  }

  /**
   * attachments[].color + blocks 조합.
   *
   * <pre>
   * 🔴 *제목* · `be1`
   * ```상세```
   * (회색 컨텍스트) traceId: ab12cd34 · path: /api/... · 발생: 1회 · 시각: ...
   * </pre>
   */
  private String buildPayload(
      AlertLevel level, String title, String body, Map<String, String> context) {
    StringBuilder headline = new StringBuilder();
    headline
        .append(level.emoji())
        .append(' ')
        .append('*')
        .append(AlertSanitizer.escapeMrkdwn(AlertSanitizer.text(title, 150)))
        .append('*')
        .append(" · `")
        .append(AlertSanitizer.escapeMrkdwn(node()))
        .append('`');

    if (body != null && !body.isBlank()) {
      String safeBody = AlertSanitizer.escapeMrkdwn(AlertSanitizer.text(body, BODY_MAX));
      headline.append("\n```").append(safeBody.replace("```", "'''")).append("```");
    }
    String sectionText = headline.toString();
    if (sectionText.length() > SECTION_MAX) {
      sectionText = sectionText.substring(0, SECTION_MAX) + "…";
    }

    ObjectNode section = objectMapper.createObjectNode();
    section.put("type", "section");
    ObjectNode sectionBody = section.putObject("text");
    sectionBody.put("type", "mrkdwn");
    sectionBody.put("text", sectionText);

    ArrayNode blocks = objectMapper.createArrayNode();
    blocks.add(section);

    if (context != null && !context.isEmpty()) {
      StringBuilder contextText = new StringBuilder();
      for (Map.Entry<String, String> entry : context.entrySet()) {
        if (contextText.length() > 0) {
          contextText.append("  ·  ");
        }
        contextText
            .append('`')
            .append(AlertSanitizer.escapeMrkdwn(entry.getKey()))
            .append("` ")
            .append(AlertSanitizer.escapeMrkdwn(String.valueOf(entry.getValue())));
      }
      ObjectNode contextBlock = objectMapper.createObjectNode();
      contextBlock.put("type", "context");
      ArrayNode elements = contextBlock.putArray("elements");
      ObjectNode element = elements.addObject();
      element.put("type", "mrkdwn");
      element.put(
          "text",
          contextText.length() > SECTION_MAX
              ? contextText.substring(0, SECTION_MAX)
              : contextText.toString());
      blocks.add(contextBlock);
    }

    ObjectNode attachment = objectMapper.createObjectNode();
    attachment.put("color", level.color());
    attachment.set("blocks", blocks);
    // 알림 미리보기/접근성용 대체 텍스트(블록 미지원 클라이언트).
    attachment.put("fallback", AlertSanitizer.escapeMrkdwn(AlertSanitizer.text(title, 150)));

    ObjectNode root = objectMapper.createObjectNode();
    ArrayNode attachments = root.putArray("attachments");
    attachments.add(attachment);
    try {
      return objectMapper.writeValueAsString(root);
    } catch (Exception e) {
      // Jackson 직렬화가 실패할 일은 사실상 없지만, 실패해도 알림 하나는 나가게 최소 페이로드로 대체.
      return "{\"text\":\"" + level.emoji() + " alert serialize failed\"}";
    }
  }

  private String resolveNodeName() {
    if (nodeName != null && !nodeName.isBlank()) {
      return nodeName.trim();
    }
    try {
      return InetAddress.getLocalHost().getHostName();
    } catch (Exception e) {
      return "unknown";
    }
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }
}
