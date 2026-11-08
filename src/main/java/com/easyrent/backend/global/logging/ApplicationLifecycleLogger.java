package com.easyrent.backend.global.logging;

import com.easyrent.backend.global.alert.AlertLevel;
import com.easyrent.backend.global.alert.AlertNotifier;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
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

  /** 정상 종료 시 남기는 표식. 다음 기동 때 이 파일이 있으면 "계획된 재기동"으로 본다. */
  private static final String CLEAN_SHUTDOWN_MARKER = ".clean-shutdown";

  /** 한 번이라도 기동한 적이 있음을 나타내는 표식. 최초 배포를 비정상 종료로 오탐하지 않기 위해 필요하다. */
  private static final String BOOT_MARKER = ".last-boot";

  private final Environment environment;
  private final SecurityAuditLogger securityAuditLogger;
  private final AlertNotifier alertNotifier;

  @Value("${log.node-name:}")
  private String nodeName;

  /** 표식 파일 위치. 로그 볼륨은 컨테이너 재생성에도 살아남으므로 여기에 둔다. */
  @Value("${log.dir:/app/logs}")
  private String logDir;

  @EventListener(ApplicationReadyEvent.class)
  public void onStarted() {
    emit("application_started");
    // 로깅이 우선 — 표식 처리/알림에서 문제가 나도 기동 로그는 이미 남았다.
    checkPreviousShutdown();
    notifyStarted();
  }

  @EventListener(ContextClosedEvent.class)
  public void onStopping() {
    emit("application_stopping");
    markCleanShutdown();
  }

  /**
   * 직전 종료가 정상이었는지 판정하고, 아니면 알림을 보낸다.
   *
   * <p>판정 근거는 표식 파일 2개다:
   *
   * <ul>
   *   <li>{@code .clean-shutdown} 있음 → 계획된 재기동. 표식을 지우고 넘어간다.
   *   <li>표식 없음 + {@code .last-boot} 있음 → 이전 프로세스가 {@code ContextClosedEvent} 도 못 남기고 사라졌다(OOM
   *       kill, SIGKILL, 호스트 다운). 알림 대상.
   *   <li>둘 다 없음 → 이 노드의 최초 기동. 오탐 방지를 위해 알리지 않는다.
   * </ul>
   */
  private void checkPreviousShutdown() {
    try {
      Path dir = Path.of(logDir);
      if (!Files.isDirectory(dir)) {
        // 로그 디렉터리가 없으면(로컬 등) 판정 자체를 건너뛴다.
        return;
      }
      String node = resolveNodeName();
      Path cleanMarker = dir.resolve(CLEAN_SHUTDOWN_MARKER + "-" + node);
      Path bootMarker = dir.resolve(BOOT_MARKER + "-" + node);

      boolean cleanShutdown = Files.isRegularFile(cleanMarker);
      boolean bootedBefore = Files.isRegularFile(bootMarker);

      if (cleanShutdown) {
        Files.deleteIfExists(cleanMarker);
      } else if (bootedBefore) {
        String previousBoot = readQuietly(bootMarker);
        Map<String, String> context = new LinkedHashMap<>();
        context.put("노드", node);
        context.put("직전기동", previousBoot);
        log.warn("previous_shutdown_unclean node={} previousBoot={}", node, previousBoot);
        alertNotifier.send(
            AlertLevel.LIFECYCLE,
            "비정상 종료 감지",
            "직전 프로세스가 정상 종료 기록 없이 사라졌습니다(OOM kill · 강제 종료 · 호스트 다운 의심).\n직전 기동 시각: " + previousBoot,
            context,
            "unclean-shutdown:" + node);
      }

      Files.writeString(bootMarker, LocalDateTime.now().toString(), StandardCharsets.UTF_8);
    } catch (Exception e) {
      // 표식 처리 실패가 기동을 막으면 안 된다.
      log.warn("[Lifecycle] 종료 표식 처리 실패: {}", e.getMessage());
    }
  }

  private void markCleanShutdown() {
    try {
      Path dir = Path.of(logDir);
      if (!Files.isDirectory(dir)) {
        return;
      }
      Files.writeString(
          dir.resolve(CLEAN_SHUTDOWN_MARKER + "-" + resolveNodeName()),
          LocalDateTime.now().toString(),
          StandardCharsets.UTF_8);
    } catch (Exception e) {
      log.warn("[Lifecycle] 정상 종료 표식 기록 실패: {}", e.getMessage());
    }
  }

  /** 기동 완료 알림. 배포·재기동 시점을 채널에 남겨 장애 타임라인의 기준선을 만든다. */
  private void notifyStarted() {
    try {
      String profiles = String.join(",", environment.getActiveProfiles());
      Map<String, String> context = new LinkedHashMap<>();
      context.put("노드", resolveNodeName());
      context.put("프로파일", profiles.isBlank() ? "-" : profiles);
      context.put("버전", resolveVersion());
      alertNotifier.send(
          AlertLevel.INFO,
          "앱 기동 완료",
          "애플리케이션이 정상 기동했습니다.",
          context,
          "startup:" + resolveNodeName());
    } catch (Exception e) {
      log.warn("[Lifecycle] 기동 알림 실패: {}", e.getMessage());
    }
  }

  private String readQuietly(Path path) {
    try {
      String value = Files.readString(path, StandardCharsets.UTF_8).strip();
      return value.isBlank() ? "-" : value;
    } catch (Exception e) {
      return "-";
    }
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
