package com.easyrent.backend.domain.v1.contract.service;

import com.easyrent.backend.domain.v1.contract.entity.AnalysisJob;
import com.easyrent.backend.domain.v1.contract.entity.AnalysisJobStatus;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

/** 잡 상태 CRUD - Redis key `job:analysis:{jobId}` 에 JSON 저장 (TTL 24h). */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnalysisJobService {

  private static final String KEY_PREFIX = "job:analysis:";
  private static final long TTL_SECONDS = 24L * 60 * 60;

  private final RedisTemplate<String, String> redisTemplate;
  private final ObjectMapper objectMapper;

  public AnalysisJob create(Long userId, String fileType, String fileName) {
    String jobId = UUID.randomUUID().toString();
    Instant now = Instant.now();
    AnalysisJob job =
        new AnalysisJob(
            jobId, userId, fileType, fileName, AnalysisJobStatus.PENDING, null, null, 0, now, now);
    save(job);
    return job;
  }

  public Optional<AnalysisJob> find(String jobId) {
    String key = key(jobId);
    try {
      String json = redisTemplate.opsForValue().get(key);
      if (json == null) {
        return Optional.empty();
      }
      return Optional.of(objectMapper.readValue(json, AnalysisJob.class));
    } catch (Exception e) {
      log.warn("[AnalysisJob] find 실패 jobId={}, err={}", jobId, e.getMessage());
      return Optional.empty();
    }
  }

  public void save(AnalysisJob job) {
    String key = key(job.jobId());
    try {
      String json = objectMapper.writeValueAsString(job);
      redisTemplate.opsForValue().set(key, json, TTL_SECONDS, TimeUnit.SECONDS);
    } catch (Exception e) {
      log.error("[AnalysisJob] save 실패 jobId={}, err={}", job.jobId(), e.getMessage(), e);
    }
  }

  /**
   * 잡 취소. 본인 잡만 취소 가능. 이미 종료 상태(DONE/FAILED/CANCELLED)면 멱등 no-op. 잡이 만료/누락된 경우도 no-op (사용자 이탈 후
   * sendBeacon 으로 호출되는 경로 고려).
   */
  public void cancel(String jobId, Long userId) {
    Optional<AnalysisJob> jobOpt = find(jobId);
    if (jobOpt.isEmpty()) {
      return;
    }
    AnalysisJob job = jobOpt.get();
    if (!job.userId().equals(userId)) {
      throw new CustomException(ErrorCode.FORBIDDEN);
    }
    AnalysisJobStatus s = job.status();
    if (s == AnalysisJobStatus.DONE
        || s == AnalysisJobStatus.FAILED
        || s == AnalysisJobStatus.CANCELLED) {
      return;
    }
    save(job.withStatus(AnalysisJobStatus.CANCELLED));
  }

  private String key(String jobId) {
    return KEY_PREFIX + jobId;
  }
}
