package com.easyrent.backend.global.alert;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.stereotype.Component;

/**
 * 같은 원인의 알림이 채널을 도배하는 것을 막는 인메모리 중복 억제기.
 *
 * <p>정책은 "첫 발생은 즉시, 나머지는 요약"이다:
 *
 * <ol>
 *   <li>키별 첫 발생 → 즉시 발송하고 억제 창(기본 5분)을 연다.
 *   <li>창이 열려 있는 동안의 동일 키 발생 → 발송하지 않고 카운트만 누적한다.
 *   <li>창이 닫히면 누적분이 1건 이상일 때 {@code "지난 N분간 M회 더 발생"} 요약 1건을 발송한다.
 * </ol>
 *
 * <p>상태는 노드 로컬(ConcurrentHashMap)이다. be1/be2 가 각자 세므로 같은 장애에 대해 노드당 1건씩, 최대 2건이 올 수 있다. 이는 의도된
 * 트레이드오프다 — 노드 간 공유 카운터(Redis)를 쓰면 Redis 장애 시 알림 자체가 죽고, "어느 노드가 아픈지"도 사라진다.
 *
 * <p>이 클래스는 절대 발송하지 않는다(슬랙 의존 없음). 요약 발송은 {@link AlertNotifier} 의 스윕 작업이 {@link #drainExpired()} 로
 * 꺼내 처리한다 — 순환 의존을 피하기 위한 구조다.
 */
@Component
public class AlertThrottle {

  /** 키 개수 상한. 시그니처 폭발(경로에 ID가 섞이는 등) 시 메모리를 지키기 위한 안전핀. */
  private static final int MAX_KEYS = 1_000;

  private final Map<String, Window> windows = new ConcurrentHashMap<>();

  /** 만료된 창이 sweep 전에 새 발생으로 교체될 때, 잃어버릴 요약을 임시로 담아 두는 큐. */
  private final Queue<Summary> pending = new ConcurrentLinkedQueue<>();

  /**
   * 발송 여부 판정.
   *
   * @param key 알림 종류 + 시그니처로 만든 억제 키
   * @param windowSeconds 억제 창 길이(초)
   * @return {@code allow=true} 면 지금 발송해야 한다
   */
  public Decision evaluate(
      String key, AlertChannel channel, AlertLevel level, String title, long windowSeconds) {
    long now = System.currentTimeMillis();
    long window = Math.max(1L, windowSeconds);
    boolean[] allow = new boolean[1];
    long[] suppressed = new long[1];

    windows.compute(
        key,
        (k, current) -> {
          if (current == null || now >= current.endMillis) {
            // 직전 창이 만료된 채 남아 있었다면 요약을 잃지 않도록 옮겨 담는다.
            if (current != null) {
              long count = current.suppressed.get();
              if (count > 0) {
                pending.offer(
                    new Summary(
                        current.channel,
                        current.level,
                        current.title,
                        count,
                        current.windowSeconds));
              }
            }
            allow[0] = true;
            return new Window(channel, level, title, now + window * 1000L, window);
          }
          suppressed[0] = current.suppressed.incrementAndGet();
          allow[0] = false;
          return current;
        });

    if (windows.size() > MAX_KEYS) {
      purge(now);
    }
    return new Decision(allow[0], suppressed[0]);
  }

  /**
   * 창이 닫힌 키들의 요약을 꺼내고 상태를 정리한다. 누적분이 0인 창은 요약 없이 제거된다(= 다음 발생이 다시 "첫 발생"이 되어 즉시 발송).
   *
   * <p>{@link AlertNotifier} 의 스케줄 스윕에서만 호출한다.
   */
  public List<Summary> drainExpired() {
    long now = System.currentTimeMillis();
    List<Summary> summaries = new ArrayList<>();

    Summary carried;
    while ((carried = pending.poll()) != null) {
      summaries.add(carried);
    }

    for (Iterator<Map.Entry<String, Window>> it = windows.entrySet().iterator(); it.hasNext(); ) {
      Map.Entry<String, Window> entry = it.next();
      Window window = entry.getValue();
      if (now < window.endMillis) {
        continue;
      }
      it.remove();
      long count = window.suppressed.get();
      if (count > 0) {
        summaries.add(
            new Summary(window.channel, window.level, window.title, count, window.windowSeconds));
      }
    }
    return summaries;
  }

  /** 상한 초과 시 만료된 창을 강제 정리(요약은 pending 으로 보존). */
  private void purge(long now) {
    for (Iterator<Map.Entry<String, Window>> it = windows.entrySet().iterator(); it.hasNext(); ) {
      Window window = it.next().getValue();
      if (now < window.endMillis) {
        continue;
      }
      it.remove();
      long count = window.suppressed.get();
      if (count > 0) {
        pending.offer(
            new Summary(window.channel, window.level, window.title, count, window.windowSeconds));
      }
    }
  }

  /** 테스트/진단용 — 현재 열려 있는 억제 창 수. */
  public int activeWindows() {
    return windows.size();
  }

  /**
   * @param allow 지금 발송해야 하면 true
   * @param suppressedSoFar 억제된 상태라면 현재까지 누적된 억제 횟수
   */
  public record Decision(boolean allow, long suppressedSoFar) {}

  /** 억제 창이 닫힌 뒤 보내는 요약 1건. */
  public record Summary(
      AlertChannel channel, AlertLevel level, String title, long count, long windowSeconds) {}

  private static final class Window {
    private final AlertChannel channel;
    private final AlertLevel level;
    private final String title;
    private final long endMillis;
    private final long windowSeconds;
    private final AtomicLong suppressed = new AtomicLong();

    private Window(
        AlertChannel channel, AlertLevel level, String title, long endMillis, long windowSeconds) {
      this.channel = channel;
      this.level = level;
      this.title = title;
      this.endMillis = endMillis;
      this.windowSeconds = windowSeconds;
    }
  }
}
