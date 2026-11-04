package com.easyrent.backend.global.scheduling;

import java.time.Duration;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * 백엔드 노드가 여러 대일 때 같은 정기 작업이 한 번만 돌도록 Redis 로 짧게 선점한다.
 *
 * <p>잠금은 실행 후에도 풀지 않고 HOLD 동안 유지해, 시계가 몇 초 어긋난 다른 노드가 늦게 와도 다시 실행하지 않는다. Redis 장애 시에는 작업을 건너뛰기보다
 * 실행한다(중복 위험보다 누락 위험이 크다).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ClusterJobLock {

  private static final Duration HOLD = Duration.ofMinutes(10);

  private final StringRedisTemplate redisTemplate;

  public boolean acquire(String job) {
    try {
      boolean acquired =
          Boolean.TRUE.equals(
              redisTemplate.opsForValue().setIfAbsent("scheduler-lock:" + job, "1", HOLD));
      if (!acquired) {
        log.info("[ClusterJobLock] 다른 노드가 실행 중이거나 이미 실행함 — 건너뜀: {}", job);
      }
      return acquired;
    } catch (Exception e) {
      log.warn("[ClusterJobLock] Redis 잠금 실패 — 이 노드에서 실행: {}", job, e);
      return true;
    }
  }
}
