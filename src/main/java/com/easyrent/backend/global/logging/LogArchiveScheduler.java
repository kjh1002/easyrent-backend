package com.easyrent.backend.global.logging;

import com.easyrent.backend.global.alert.AlertLevel;
import com.easyrent.backend.global.alert.SlackNotifier;
import com.easyrent.backend.global.util.OciUtil;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 로컬 로그 파일을 OCI Object Storage 로 밀어 올리는 오프박스 아카이버.
 *
 * <p>목적은 <b>증거 보존</b>이다. 서버가 죽거나(디스크/인스턴스 소실), 침해로 로컬 로그가 지워지더라도 최근 몇 분 전까지의 로그가 버킷에 남아 있어야 한다. 그래서
 * 하루 1회가 아니라 기본 5분 주기로 동작한다.
 *
 * <p>동작:
 *
 * <ol>
 *   <li>롤링이 끝난 {@code *.jsonl.gz} 를 모두 업로드
 *   <li>지금 쓰고 있는 활성 파일({@code easyrent.jsonl}, {@code security.jsonl})을 gzip 스냅샷으로 업로드 (같은 키를 매번
 *       덮어씀 — 버킷 버저닝으로 과거본 보존)
 * </ol>
 *
 * <p>업로드 이력은 {@code ${LOG_DIR}/.uploaded} 에 {@code 파일명=바이트수} 로 기록해 중복 업로드를 막고, 파일이 커졌으면 다시 올린다.
 *
 * <p><b>로컬 로그 파일은 절대 삭제·수정하지 않는다.</b> 로컬 보존은 logback 의 maxHistory 가 담당한다. (이 클래스가 만드는 임시 gzip 스냅샷만
 * 업로드 후 정리한다.)
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "log.archive.enabled", havingValue = "true", matchIfMissing = true)
public class LogArchiveScheduler {

  private static final String STATE_FILE_NAME = ".uploaded";
  private static final String CONTENT_TYPE_GZIP = "application/gzip";
  private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");

  /** 롤링 완료 파일명에서 yyyy-MM 추출용 (예: easyrent-2026-08-01.0.jsonl.gz). */
  private static final Pattern FILE_DATE = Pattern.compile("(\\d{4})-(\\d{2})-\\d{2}");

  /** 활성 파일 이름 → 보안 로그 여부. */
  private static final Map<String, Boolean> ACTIVE_FILES =
      Map.of("easyrent.jsonl", Boolean.FALSE, "security.jsonl", Boolean.TRUE);

  private final OciUtil ociUtil;
  private final SlackNotifier slackNotifier;

  @Value("${log.dir:/app/logs}")
  private String logDir;

  @Value("${log.node-name:}")
  private String nodeName;

  @Value("${log.archive.bucket:}")
  private String archiveBucket;

  @Value("${bucket.name:}")
  private String defaultBucket;

  /** 기본 5분 주기. 공격자가 지우기 전에 오프박스로 나가 있어야 하므로 하루 1회로 두지 않는다. */
  @Scheduled(cron = "${log.archive.cron:0 */5 * * * *}")
  public void archive() {
    Path dir = Path.of(logDir);
    if (!Files.isDirectory(dir)) {
      log.debug("[LogArchive] 로그 디렉터리 없음: {}", dir);
      return;
    }
    String bucket = resolveBucket();
    if (bucket == null || bucket.isBlank()) {
      log.warn("[LogArchive] 업로드 버킷 미설정 — 아카이브 건너뜀");
      return;
    }
    String node = resolveNodeName();
    Map<String, Long> state = loadState(dir);
    boolean stateChanged = false;

    stateChanged |= uploadRolledFiles(dir, bucket, node, state);
    stateChanged |= uploadActiveSnapshots(dir, bucket, node, state);

    if (stateChanged) {
      saveState(dir, state);
    }
  }

  /** 롤링이 끝난 .gz 파일 업로드. 이미 같은 크기로 올린 파일은 건너뛴다. */
  private boolean uploadRolledFiles(Path dir, String bucket, String node, Map<String, Long> state) {
    List<Path> candidates = new ArrayList<>();
    try (Stream<Path> files = Files.list(dir)) {
      files
          .filter(Files::isRegularFile)
          .filter(p -> p.getFileName().toString().endsWith(".jsonl.gz"))
          .forEach(candidates::add);
    } catch (IOException e) {
      log.error("[LogArchive] 로그 디렉터리 조회 실패: {}", e.getMessage(), e);
      return false;
    }

    boolean changed = false;
    for (Path file : candidates) {
      String fileName = file.getFileName().toString();
      long size;
      try {
        size = Files.size(file);
      } catch (IOException e) {
        continue;
      }
      Long uploaded = state.get(fileName);
      if (uploaded != null && uploaded >= size) {
        continue;
      }
      boolean security = fileName.startsWith("security-");
      String objectName = objectKey(node, security, yearMonthOf(fileName, file), fileName);
      if (upload(bucket, objectName, file.toFile())) {
        state.put(fileName, size);
        changed = true;
      }
    }
    return changed;
  }

  /** 현재 쓰고 있는 파일을 gzip 스냅샷으로 업로드. 키는 날짜별 고정이라 매 주기 덮어쓴다. */
  private boolean uploadActiveSnapshots(
      Path dir, String bucket, String node, Map<String, Long> state) {
    boolean changed = false;
    String today = LocalDate.now().format(DATE);

    for (Map.Entry<String, Boolean> entry : ACTIVE_FILES.entrySet()) {
      Path file = dir.resolve(entry.getKey());
      if (!Files.isRegularFile(file)) {
        continue;
      }
      long size;
      try {
        size = Files.size(file);
      } catch (IOException e) {
        continue;
      }
      if (size == 0) {
        continue;
      }
      String stateKey = entry.getKey() + "@" + today;
      Long uploaded = state.get(stateKey);
      if (uploaded != null && uploaded >= size) {
        continue;
      }

      Path snapshot = null;
      try {
        snapshot = gzipSnapshot(file);
        String objectName =
            objectKey(node, entry.getValue(), today.substring(0, 7), today + "-current.jsonl.gz");
        if (upload(bucket, objectName, snapshot.toFile())) {
          state.put(stateKey, size);
          changed = true;
        }
      } catch (IOException e) {
        log.error("[LogArchive] 활성 로그 스냅샷 실패 file={}: {}", entry.getKey(), e.getMessage(), e);
      } finally {
        deleteQuietly(snapshot);
      }
    }
    return changed;
  }

  /** 키: logs/{node}[/security]/{yyyy}/{MM}/{fileName} */
  private String objectKey(String node, boolean security, String yearMonth, String fileName) {
    String[] parts = yearMonth.split("-");
    String year = parts.length > 0 ? parts[0] : "0000";
    String month = parts.length > 1 ? parts[1] : "00";
    return "logs/"
        + node
        + (security ? "/security" : "")
        + "/"
        + year
        + "/"
        + month
        + "/"
        + fileName;
  }

  private boolean upload(String bucket, String objectName, java.io.File file) {
    try {
      String sha256 = ociUtil.uploadObject(bucket, objectName, file, CONTENT_TYPE_GZIP);
      log.info(
          "[LogArchive] 업로드 완료 bucket={} object={} bytes={} sha256={}",
          bucket,
          objectName,
          file.length(),
          sha256);
      return true;
    } catch (Exception e) {
      // 업로드 실패가 앱에 영향을 주면 안 된다. 다음 주기에 재시도된다.
      log.error("[LogArchive] 업로드 실패 object={}: {}", objectName, e.getMessage(), e);
      notifyUploadFailure(bucket, e);
      return false;
    }
  }

  /**
   * 오프박스 업로드 실패 알림.
   *
   * <p>업로드가 계속 실패하면 <b>증거 보존이 끊긴다</b> — 침해 시 로컬 로그와 함께 사라진다. 5분마다 재시도하므로 억제 키는 버킷으로 잡아 창당 1건만 보낸다.
   */
  private void notifyUploadFailure(String bucket, Exception e) {
    try {
      slackNotifier.send(
          AlertLevel.WARN,
          "로그 업로드 실패",
          "오프박스 아카이브 업로드가 실패했습니다. 계속되면 로그 증거 보존이 끊깁니다.\n예외=" + e.getClass().getSimpleName(),
          Map.of("버킷", bucket, "노드", resolveNodeName()),
          "log-upload:" + bucket);
    } catch (Exception ignored) {
      // 알림 실패가 아카이브 루프를 멈추면 안 된다.
    }
  }

  /** 활성 로그 파일을 임시 gzip 파일로 복사(원본은 건드리지 않음). */
  private Path gzipSnapshot(Path source) throws IOException {
    Path temp = Files.createTempFile("easyrent-log-snapshot-", ".gz");
    try (InputStream in = Files.newInputStream(source, StandardOpenOption.READ);
        OutputStream out = new GZIPOutputStream(Files.newOutputStream(temp))) {
      in.transferTo(out);
    }
    return temp;
  }

  private void deleteQuietly(Path path) {
    if (path == null) {
      return;
    }
    try {
      Files.deleteIfExists(path);
    } catch (IOException ignored) {
      // 임시 파일 정리 실패는 무시
    }
  }

  /** 파일명에서 yyyy-MM 추출, 실패 시 파일 수정시각 기준. */
  private String yearMonthOf(String fileName, Path file) {
    Matcher matcher = FILE_DATE.matcher(fileName);
    if (matcher.find()) {
      return matcher.group(1) + "-" + matcher.group(2);
    }
    try {
      LocalDate modified =
          Files.getLastModifiedTime(file).toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
      return modified.format(DateTimeFormatter.ofPattern("yyyy-MM"));
    } catch (IOException e) {
      return LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM"));
    }
  }

  private Map<String, Long> loadState(Path dir) {
    Map<String, Long> state = new LinkedHashMap<>();
    Path stateFile = dir.resolve(STATE_FILE_NAME);
    if (!Files.isRegularFile(stateFile)) {
      return state;
    }
    try {
      for (String line : Files.readAllLines(stateFile, StandardCharsets.UTF_8)) {
        int sep = line.lastIndexOf('=');
        if (sep <= 0) {
          continue;
        }
        try {
          state.put(line.substring(0, sep), Long.parseLong(line.substring(sep + 1).trim()));
        } catch (NumberFormatException ignored) {
          // 손상된 라인은 무시 → 해당 파일은 다시 업로드됨(멱등)
        }
      }
    } catch (IOException e) {
      log.warn("[LogArchive] 업로드 상태파일 읽기 실패: {}", e.getMessage());
    }
    return state;
  }

  private void saveState(Path dir, Map<String, Long> state) {
    StringBuilder sb = new StringBuilder();
    state.forEach((k, v) -> sb.append(k).append('=').append(v).append('\n'));
    try {
      Files.writeString(
          dir.resolve(STATE_FILE_NAME),
          sb.toString(),
          StandardCharsets.UTF_8,
          StandardOpenOption.CREATE,
          StandardOpenOption.TRUNCATE_EXISTING,
          StandardOpenOption.WRITE);
    } catch (IOException e) {
      log.warn("[LogArchive] 업로드 상태파일 쓰기 실패: {}", e.getMessage());
    }
  }

  private String resolveBucket() {
    return (archiveBucket != null && !archiveBucket.isBlank())
        ? archiveBucket.trim()
        : defaultBucket;
  }

  /** 노드명: LOG_NODE_NAME 우선(be1/be2), 없으면 호스트명. 노드 간 객체 키 충돌 방지. */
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
}
