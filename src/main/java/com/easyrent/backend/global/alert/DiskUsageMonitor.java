package com.easyrent.backend.global.alert;

import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 로그 파티션 사용률 감시.
 *
 * <p>로그·아카이브가 쌓여 디스크가 차면 로그 기록이 멈추고(=증거 유실) 이어서 DB/앱이 죽는다. 임계치를 넘긴 순간이 아니라 <b>넘기기 전에</b> 알아야 하므로
 * 85%(기본)에서 미리 경고한다.
 *
 * <p>검사는 1시간마다, 알림은 억제 창 24시간 — 디스크는 몇 시간 단위로 차오르므로 매시간 알림을 보내면 채널만 시끄러워지고 정작 다른 알림을 묻는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DiskUsageMonitor {

  /** 알림 억제 창 = 1일. 검사(1시간)보다 길게 두어 "1일 1회" 알림이 된다. */
  private static final long ONE_DAY_SECONDS = 86_400L;

  private static final long GIB = 1024L * 1024L * 1024L;

  private final AlertNotifier alertNotifier;

  @Value("${log.dir:/app/logs}")
  private String logDir;

  @Value("${alert.disk.threshold-percent:85}")
  private int thresholdPercent;

  /** 매시 3분에 검사(정각 배치들과 겹치지 않게 살짝 비켜 둔다). */
  @Scheduled(cron = "${alert.disk.cron:0 3 * * * *}")
  public void checkDiskUsage() {
    if (!alertNotifier.isEnabled()) {
      return;
    }
    try {
      Path target = Path.of(logDir);
      if (!Files.exists(target)) {
        // 로그 디렉터리가 아직 없으면 앱이 도는 파티션을 대신 본다.
        target = Path.of(System.getProperty("user.dir", "."));
      }
      FileStore store = Files.getFileStore(target);
      long total = store.getTotalSpace();
      if (total <= 0L) {
        return;
      }
      long usable = store.getUsableSpace();
      long used = total - usable;
      long usedPercent = Math.round(used * 100.0d / total);

      if (usedPercent < thresholdPercent) {
        return;
      }

      Map<String, String> context = new LinkedHashMap<>();
      context.put("경로", target.toString());
      context.put("사용률", usedPercent + "%");
      context.put("임계", thresholdPercent + "%");

      String body =
          String.format(
              "로그 파티션 사용률 %d%% (임계 %d%%)%n전체 %.1fGiB / 사용 %.1fGiB / 여유 %.1fGiB",
              usedPercent,
              thresholdPercent,
              total / (double) GIB,
              used / (double) GIB,
              usable / (double) GIB);

      alertNotifier.send(
          AlertLevel.WARN,
          "디스크 사용률 임계 초과",
          body,
          context,
          "disk:" + alertNotifier.node(),
          ONE_DAY_SECONDS);
    } catch (Exception e) {
      // 감시 실패가 앱에 영향을 주면 안 된다.
      log.warn("[Alert] 디스크 사용률 검사 실패: {}", e.getMessage());
    }
  }
}
