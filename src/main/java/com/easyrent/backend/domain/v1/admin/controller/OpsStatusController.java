package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.global.alert.AlertLevel;
import com.easyrent.backend.global.alert.AlertNotifier;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.scheduling.ClusterJobLock;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 서버 현황판 데이터.
 *
 * <p>모니터링 서버(로드밸런서)의 수집기가 프로메테우스 값을 요약해 15초마다 밀어 넣고(사설망 전용), 관리자 화면이 읽어 간다. 프로메테우스 자체는 계속 로드밸런서
 * 안에서만 열려 있다. 요약에는 외부 감시(OCI 알람) 설정 상태도 실려 오며, 이상이 있으면 여기서 알림을 보낸다 — 외부 감시가 서버를 보고, 서버가 외부 감시를 보는
 * 양방향 점검.
 */
@RestController
@RequiredArgsConstructor
public class OpsStatusController {

  static final String KEY = "ops:status";
  static final String SEEN_KEY = "ops:status:seen";
  private static final int TTL_SECONDS = 120;
  private static final int MAX_BODY = 32_000;

  private final RedisTemplate<String, String> redisTemplate;
  private final ObjectMapper objectMapper;
  private final AlertNotifier alertNotifier;
  private final ClusterJobLock clusterJobLock;

  /** 수집기 전용 — SecurityConfig 에서 사설망 직접 호출만 허용(nginx 경유 요청은 거부). */
  @PostMapping("/internal/ops/status")
  public Map<String, Object> push(@RequestBody String body) {
    JsonNode json;
    try {
      if (body.length() > MAX_BODY) throw new IllegalArgumentException("too large");
      json = objectMapper.readTree(body);
    } catch (Exception e) {
      throw new CustomException(ErrorCode.INVALID_INPUT);
    }
    redisTemplate.opsForValue().set(KEY, body, TTL_SECONDS, TimeUnit.SECONDS);
    redisTemplate.opsForValue().set(SEEN_KEY, "1");

    JsonNode watch = json.path("watch");
    // 같은 이상은 6시간에 한 번만 알린다(수집기는 15초마다 같은 내용을 보낸다).
    if (watch.has("ok")
        && !watch.path("ok").asBoolean()
        && Boolean.TRUE.equals(
            redisTemplate.opsForValue().setIfAbsent("ops:watch:alerted", "1", 6, TimeUnit.HOURS))) {
      alertNotifier.send(
          AlertLevel.CRITICAL,
          "외부 감시 이상",
          "서버를 바깥에서 지켜보는 OCI 알람 설정에 문제가 있습니다: " + watch.path("detail").asText("상세 없음"),
          Map.of(),
          "ops-watch-broken");
    }
    return Map.of("stored", true);
  }

  /**
   * 관리자 화면용. 수집이 끊겨 값이 만료됐으면 {@code {"stale": true}}.
   *
   * <p>저장해 둔 JSON 글자를 그대로 내려준다. JsonNode 로 돌려주면 응답 변환기가 내용 대신 객체 속성을 내보낸다.
   */
  @GetMapping(value = "/api/v1/admin/ops/status", produces = "application/json;charset=UTF-8")
  public String status() {
    String body = redisTemplate.opsForValue().get(KEY);
    return body == null ? "{\"stale\":true}" : body;
  }

  /** 수집기가 한 번이라도 붙은 뒤 값이 끊기면 알린다(모니터링 서버·수집기 장애). 중복 알림은 AlertNotifier 가 묶는다. */
  @Scheduled(fixedDelay = 300_000, initialDelay = 300_000)
  public void alertWhenCollectorSilent() {
    if (Boolean.TRUE.equals(redisTemplate.hasKey(SEEN_KEY))
        && !Boolean.TRUE.equals(redisTemplate.hasKey(KEY))
        && clusterJobLock.acquire("ops-collector-silent")) {
      alertNotifier.send(
          AlertLevel.CRITICAL,
          "서버 현황 수집 끊김",
          "모니터링 서버에서 " + TTL_SECONDS + "초 넘게 현황이 오지 않습니다. 로드밸런서 또는 수집기를 확인하세요.",
          Map.of(),
          "ops-collector-silent");
    }
  }
}
