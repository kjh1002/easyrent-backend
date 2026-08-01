package com.zette.backend.global.logging;

import java.net.InetAddress;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

/**
 * 애플리케이션 기동/종료 이벤트 기록.
 *
 * <p>{@code application_stopping} 없이 {@code application_started} 만 이어지면 비정상 종료(OOM kill, 강제 종료, 호스트
 * 다운)로 판별할 수 있다. 사후 장애 조사에서 "언제부터 죽어 있었는가"를 가르는 기준선이 된다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApplicationLifecycleLogger {

  private final Environment environment;
  private final SecurityAuditLogger securityAuditLogger;

  @Value("${log.node-name:}")
  private String nodeName;

  @EventListener(ApplicationReadyEvent.class)
  public void onStarted() {
    emit("application_started");
  }

  @EventListener(ContextClosedEvent.class)
  public void onStopping() {
    emit("application_stopping");
  }

  private void emit(String eventType) {
    String node = resolveNodeName();
    String profiles = String.join(",", environment.getActiveProfiles());
    String version = resolveVersion();

    Map<String, String> fields = new LinkedHashMap<>();
    fields.put("eventType", eventType);
    fields.put("node", node);
    fields.put("profiles", profiles.isBlank() ? "-" : profiles);
    fields.put("version", version);
    fields.put("pid", String.valueOf(ProcessHandle.current().pid()));

    try {
      fields.forEach(MDC::put);
      log.info(
          "{} node={} profiles={} version={} pid={}",
          eventType,
          node,
          fields.get("profiles"),
          version,
          fields.get("pid"));
    } finally {
      fields.keySet().forEach(MDC::remove);
    }

    // 보안 로그에도 남긴다 — 재기동은 로그 유실/침해 조사 타임라인의 기준점이다.
    Map<String, String> extra = new LinkedHashMap<>();
    extra.put("profiles", fields.get("profiles"));
    extra.put("version", version);
    extra.put("pid", fields.get("pid"));
    securityAuditLogger.event(
        eventType, "system", "APPLICATION", node, SecurityAuditLogger.RESULT_SUCCESS, extra);
  }

  /** 노드명: LOG_NODE_NAME 우선, 없으면 호스트명. be1/be2 구분용. */
  String resolveNodeName() {
    if (nodeName != null && !nodeName.isBlank()) {
      return nodeName.trim();
    }
    try {
      return InetAddress.getLocalHost().getHostName();
    } catch (Exception e) {
      return "unknown";
    }
  }

  private String resolveVersion() {
    String version = getClass().getPackage().getImplementationVersion();
    return (version == null || version.isBlank()) ? "unknown" : version;
  }
}
