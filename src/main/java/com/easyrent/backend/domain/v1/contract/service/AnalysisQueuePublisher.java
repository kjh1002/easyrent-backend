package com.easyrent.backend.domain.v1.contract.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Base64;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

/** Redis List 기반 분석 잡 큐 publisher (LPUSH, 워커는 BRPOP 으로 소비). */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnalysisQueuePublisher {

  public static final String QUEUE_KEY = "queue:analysis";

  private final RedisTemplate<String, String> redisTemplate;
  private final ObjectMapper objectMapper;

  public void enqueue(
      String jobId,
      Long userId,
      Long contractId,
      String fileType,
      String fileName,
      String mimeType,
      byte[] bytes) {
    QueuePayload payload =
        new QueuePayload(
            jobId,
            userId,
            contractId,
            fileType,
            fileName,
            mimeType,
            Base64.getEncoder().encodeToString(bytes));
    try {
      String json = objectMapper.writeValueAsString(payload);
      redisTemplate.opsForList().leftPush(QUEUE_KEY, json);
    } catch (Exception e) {
      log.error("[AnalysisQueue] enqueue 실패 jobId={}, err={}", jobId, e.getMessage(), e);
      throw new IllegalStateException("잡 큐 등록 실패", e);
    }
  }

  /**
   * 큐 페이로드 - 파일 바이트는 base64 로 직렬화. contractId 는 분석 성공 시 워커가 contract.status 를 ACTIVE 로 전이하기 위해 사용.
   * null 이면 status 전이 없이 분석만 수행.
   */
  @JsonInclude(JsonInclude.Include.NON_NULL)
  public record QueuePayload(
      String jobId,
      Long userId,
      Long contractId,
      String fileType,
      String fileName,
      String mimeType,
      String fileContentBase64) {}
}
