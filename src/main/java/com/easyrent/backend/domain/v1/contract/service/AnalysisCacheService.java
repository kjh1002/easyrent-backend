package com.easyrent.backend.domain.v1.contract.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

/** 문서 분석 결과 캐시 - 파일 SHA-256 + fileType 기준, Redis TTL 7일 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AnalysisCacheService {

  private static final String KEY_PREFIX = "cache:analysis:";
  private static final long TTL_SECONDS = 7L * 24 * 60 * 60;

  private final RedisTemplate<String, String> redisTemplate;
  private final ObjectMapper objectMapper = new ObjectMapper();

  public String hash(byte[] content) {
    try {
      MessageDigest digest = MessageDigest.getInstance("SHA-256");
      byte[] bytes = digest.digest(content);
      StringBuilder sb = new StringBuilder(bytes.length * 2);
      for (byte b : bytes) {
        sb.append(String.format("%02x", b));
      }
      return sb.toString();
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException("SHA-256 unavailable", e);
    }
  }

  public Optional<CachedAnalysis> lookup(String fileHash, String fileType) {
    String key = key(fileHash, fileType);
    try {
      String json = redisTemplate.opsForValue().get(key);
      if (json == null) {
        return Optional.empty();
      }
      return Optional.of(objectMapper.readValue(json, CachedAnalysis.class));
    } catch (Exception e) {
      log.warn("[AnalysisCache] lookup 실패 key={}, err={}", key, e.getMessage());
      return Optional.empty();
    }
  }

  public void store(String fileHash, String fileType, CachedAnalysis cached) {
    String key = key(fileHash, fileType);
    try {
      String json = objectMapper.writeValueAsString(cached);
      redisTemplate.opsForValue().set(key, json, TTL_SECONDS, TimeUnit.SECONDS);
    } catch (Exception e) {
      log.warn("[AnalysisCache] store 실패 key={}, err={}", key, e.getMessage());
    }
  }

  private String key(String fileHash, String fileType) {
    return KEY_PREFIX + fileHash + ":" + fileType;
  }

  /** 캐시에는 사용자별로 달라지는 fileName 을 제외한 결과만 저장 */
  public record CachedAnalysis(boolean success, String failReason) {}
}
