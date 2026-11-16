package com.easyrent.backend.domain.v1.admin.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.easyrent.backend.global.alert.AlertLevel;
import com.easyrent.backend.global.alert.AlertNotifier;
import com.easyrent.backend.global.exception.CustomException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@Tag("unit")
class OpsStatusControllerTest {

  @SuppressWarnings("unchecked")
  private final RedisTemplate<String, String> redis = mock(RedisTemplate.class);

  @SuppressWarnings("unchecked")
  private final ValueOperations<String, String> ops = mock(ValueOperations.class);

  private final AlertNotifier alerts = mock(AlertNotifier.class);
  private final OpsStatusController controller =
      new OpsStatusController(
          redis,
          new ObjectMapper(),
          alerts,
          mock(com.easyrent.backend.global.scheduling.ClusterJobLock.class));

  @Test
  @DisplayName("현황은 만료 시간과 함께 저장, 외부 감시 이상이면 알림, JSON 아니면 거부, 값 없으면 stale")
  void pushAndRead() throws Exception {
    when(redis.opsForValue()).thenReturn(ops);
    when(ops.setIfAbsent(any(), any(), anyLong(), any())).thenReturn(true);

    controller.push("{\"watch\":{\"ok\":true}}");
    verify(ops).set(eq(OpsStatusController.KEY), any(), anyLong(), any());
    verify(alerts, never()).send(any(AlertLevel.class), any(), any(), any(), any(String.class));

    controller.push("{\"watch\":{\"ok\":false,\"detail\":\"알람 꺼짐\"}}");
    verify(alerts).send(eq(AlertLevel.CRITICAL), any(), any(), any(), eq("ops-watch-broken"));

    assertThatThrownBy(() -> controller.push("not json {")).isInstanceOf(CustomException.class);

    when(ops.get(OpsStatusController.KEY)).thenReturn(null);
    assertThat(controller.status()).isEqualTo("{\"stale\":true}");
    when(ops.get(OpsStatusController.KEY)).thenReturn("{\"ts\":1}");
    assertThat(controller.status()).isEqualTo("{\"ts\":1}");
  }
}
