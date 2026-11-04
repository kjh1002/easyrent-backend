package com.easyrent.backend.global.scheduling;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.time.Duration;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@Tag("unit")
class ClusterJobLockTest {

  @Test
  @DisplayName("먼저 잡은 노드만 실행하고, Redis 장애 시에는 실행한다")
  @SuppressWarnings("unchecked")
  void acquire() {
    StringRedisTemplate redis = mock(StringRedisTemplate.class);
    ValueOperations<String, String> ops = mock(ValueOperations.class);
    when(redis.opsForValue()).thenReturn(ops);
    ClusterJobLock lock = new ClusterJobLock(redis);

    when(ops.setIfAbsent(eq("scheduler-lock:contract-cycle"), anyString(), any(Duration.class)))
        .thenReturn(true, false);
    assertThat(lock.acquire("contract-cycle")).isTrue();
    assertThat(lock.acquire("contract-cycle")).isFalse();

    when(ops.setIfAbsent(eq("scheduler-lock:payment-reminder"), anyString(), any(Duration.class)))
        .thenThrow(new RuntimeException("redis down"));
    assertThat(lock.acquire("payment-reminder")).isTrue();
  }
}
