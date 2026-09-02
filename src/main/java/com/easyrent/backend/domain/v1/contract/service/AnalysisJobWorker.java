package com.easyrent.backend.domain.v1.contract.service;

import com.easyrent.backend.domain.v1.contract.entity.AnalysisJob;
import com.easyrent.backend.domain.v1.contract.entity.AnalysisJobStatus;
import com.easyrent.backend.domain.v1.contract.service.AnalysisQueuePublisher.QueuePayload;
import com.easyrent.backend.domain.v1.contract.service.GeminiOcrService.AnalysisResult;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Redis List 큐를 BRPOP 으로 소비하는 비동기 분석 워커.
 *
 * <p>실패 정책:
 *
 * <ul>
 *   <li>429 (레이트리미트) : 같은 워커에서 백오프 후 재시도 (최대 N회)
 *   <li>그 외 예외 : FAILED 마킹
 * </ul>
 */
@Slf4j
@Component
public class AnalysisJobWorker implements org.springframework.context.SmartLifecycle {

  @Value("${analysis.worker.thread-count:8}")
  private int threadCount;

  @Value("${analysis.worker.poll-timeout-ms:5000}")
  private long pollTimeoutMs;

  @Value("${analysis.worker.max-attempts:5}")
  private int maxAttempts;

  @Value("${analysis.worker.rate-limit-backoff-ms:2000}")
  private long rateLimitBackoffMs;

  private final RedisTemplate<String, String> redisTemplate;
  private final ObjectMapper objectMapper;
  private final AnalysisJobService jobService;
  private final GeminiOcrService geminiOcrService;
  private final ContractService contractService;

  private final java.util.List<Thread> workers = new java.util.ArrayList<>();
  private volatile boolean running = false;
  // 컨텍스트 종료 시작 플래그. ContextClosedEvent 는 bean destroy 보다 먼저 발행되므로,
  // Redis 연결 팩토리가 내려가기 전에 이 값이 true 가 된다 → 종료 중 폴링 예외를 확실히 구분한다.
  private volatile boolean shuttingDown = false;

  public AnalysisJobWorker(
      RedisTemplate<String, String> redisTemplate,
      ObjectMapper objectMapper,
      AnalysisJobService jobService,
      GeminiOcrService geminiOcrService,
      ContractService contractService) {
    this.redisTemplate = redisTemplate;
    this.objectMapper = objectMapper;
    this.jobService = jobService;
    this.geminiOcrService = geminiOcrService;
    this.contractService = contractService;
  }

  @Override
  public void start() {
    running = true;
    for (int i = 0; i < threadCount; i++) {
      Thread t = new Thread(this::loop, "analysis-worker-" + i);
      t.setDaemon(true);
      t.start();
      workers.add(t);
    }
    log.info("[AnalysisJobWorker] {} 개 워커 스레드 시작", threadCount);
  }

  @Override
  public void stop() {
    running = false;
    for (Thread t : workers) {
      t.interrupt();
    }
    // Redis 커넥션 팩토리가 닫히기 전에 폴링이 실제로 빠져나가도록 잠깐 기다린다.
    // 이걸 안 하면 대기 중이던 rightPop 이 '연결 종료' 예외를 받아 ERROR 로 찍히고,
    // 배포마다 가짜 장애 알림이 발생한다.
    for (Thread t : workers) {
      try {
        t.join(1000);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        break;
      }
    }
    workers.clear();
    log.info("[AnalysisJobWorker] 워커 종료 완료");
  }

  /** 컨텍스트 종료 개시 감지 — bean destroy(연결 팩토리 stop) 이전에 실행되어 종료 상태를 미리 표시한다. */
  @EventListener(ContextClosedEvent.class)
  void onContextClosing() {
    shuttingDown = true;
  }

  @Override
  public boolean isRunning() {
    return running;
  }

  /** 웹서버·Redis 등 기반 빈보다 늦게 시작하고, 종료 시에는 가장 먼저 멈춘다. */
  @Override
  public int getPhase() {
    return Integer.MAX_VALUE;
  }

  private void loop() {
    while (running) {
      try {
        String payload =
            redisTemplate
                .opsForList()
                .rightPop(AnalysisQueuePublisher.QUEUE_KEY, pollTimeoutMs, TimeUnit.MILLISECONDS);
        if (payload != null) {
          process(payload);
        }
      } catch (Exception e) {
        if (!running || shuttingDown || Thread.currentThread().isInterrupted()) {
          return;
        }
        // 종료 절차 중 커넥션이 먼저 닫히면 폴링이 예외를 받는다. 장애가 아니므로 알림 대상에서 뺀다.
        if (isShutdownNoise(e)) {
          log.info("[AnalysisJobWorker] 종료 중 폴링 중단: {}", e.getMessage());
          return;
        }
        log.error("[AnalysisJobWorker] 폴링 오류: {}", e.getMessage(), e);
        sleepQuiet(1000);
      }
    }
  }

  /** 커넥션 종료·인터럽트로 인한 예외인지(= 앱 종료 소음인지) 판별. */
  private boolean isShutdownNoise(Throwable e) {
    for (Throwable t = e; t != null && t != t.getCause(); t = t.getCause()) {
      if (t instanceof InterruptedException) {
        return true;
      }
      String m = t.getMessage();
      if (m != null) {
        String lower = m.toLowerCase();
        if (lower.contains("connection is closed")
            || lower.contains("connection closed")
            || lower.contains("shutting down")
            || lower.contains("shutdown")
            || lower.contains("was interrupted")) {
          return true;
        }
      }
    }
    return false;
  }

  private void process(String payloadJson) {
    QueuePayload payload;
    try {
      payload = objectMapper.readValue(payloadJson, QueuePayload.class);
    } catch (Exception e) {
      log.error("[AnalysisJobWorker] 페이로드 파싱 실패: {}", e.getMessage(), e);
      return;
    }
    String jobId = payload.jobId();

    Optional<AnalysisJob> jobOpt = jobService.find(jobId);
    if (jobOpt.isEmpty()) {
      log.warn("[AnalysisJobWorker] 잡 상태 없음 jobId={} (만료 또는 누락)", jobId);
      return;
    }
    if (jobOpt.get().status() == AnalysisJobStatus.CANCELLED) {
      return;
    }

    byte[] bytes;
    try {
      bytes = Base64.getDecoder().decode(payload.fileContentBase64());
    } catch (Exception e) {
      jobService.save(jobOpt.get().asFailed("파일 디코딩 실패"));
      return;
    }

    int attempts = 0;
    while (attempts < maxAttempts) {
      attempts++;
      AnalysisJob current = jobService.find(jobId).orElse(jobOpt.get());
      if (current.status() == AnalysisJobStatus.CANCELLED) {
        return;
      }
      jobService.save(current.withAttempts(attempts).withStatus(AnalysisJobStatus.PROCESSING));

      long startedAt = System.currentTimeMillis();
      try {
        AnalysisResult result =
            geminiOcrService.analyzeBytes(
                bytes, payload.fileName(), payload.mimeType(), payload.fileType());
        // 잡의 성공/실패는 '최종 검수결과'(유효성 + 입력값 대조)를 반영한다.
        // 프론트가 이 잡 결과로 승인 여부를 표시하므로, 대조까지 끝낸 뒤 확정해야
        // "프론트=승인 / 백엔드=검수대기" 불일치가 생기지 않는다.
        boolean jobSuccess = result.success();
        String jobFailReason = result.failReason();
        if (payload.contractId() != null) {
          try {
            Instant jobEnqueuedAt = current.createdAt();
            if (result.success()) {
              if ("lease".equals(payload.fileType())) {
                // 유효성 통과 → 사용자 입력값과 계약서 내용을 대조해 자동 검수
                var extracted = geminiOcrService.extractLeaseFields(bytes, payload.mimeType());
                if (extracted.isPresent()) {
                  String mismatchReason =
                      contractService.reviewAgainstDocument(
                          payload.contractId(), extracted.get(), jobEnqueuedAt);
                  if (mismatchReason != null) {
                    // 대조 불일치/고액 월세 → AUTO_FAILED(수동 검수). 잡도 실패로 확정.
                    jobSuccess = false;
                    jobFailReason = mismatchReason;
                  }
                } else {
                  // 추출 실패 → 대조 불가 → 안전하게 수동 검수로
                  contractService.markPendingManualReview(
                      payload.contractId(), "계약서 내용을 자동으로 읽지 못했어요. 관리자가 직접 확인할게요.", jobEnqueuedAt);
                  jobSuccess = false;
                  jobFailReason = "계약서 내용을 자동으로 읽지 못했어요. 관리자가 직접 확인할게요.";
                }
              } else {
                // 연장/사업자 등은 대조 없이 기존 흐름(유효성만)
                contractService.markActiveAfterAnalysis(payload.contractId(), jobEnqueuedAt);
              }
            } else {
              // Gemini 보류 → 관리자 수동 검수 큐로 이관
              contractService.markPendingManualReview(
                  payload.contractId(), result.failReason(), jobEnqueuedAt);
            }
          } catch (Exception e) {
            log.error(
                "[AnalysisJobWorker] contract 상태 전이 실패 jobId={} contractId={}: {}",
                jobId,
                payload.contractId(),
                e.getMessage(),
                e);
            // 대조/전이 중 오류 → 안전 폴백: 수동 검수
            try {
              contractService.markPendingManualReview(
                  payload.contractId(),
                  "계약서 자동 대조 중 오류가 발생했어요. 관리자가 직접 확인할게요.",
                  current.createdAt());
            } catch (Exception ignored) {
              // 폴백도 실패하면 포기
            }
            jobSuccess = false;
            jobFailReason = "계약서 자동 대조 중 오류가 발생했어요. 관리자가 직접 확인할게요.";
          }
        }
        // AI 판정 결과 — 문서 원문·파일명(이름 포함 가능)은 남기지 않고 판정 결과만 남긴다.
        log.info(
            "[AI_REVIEW] judgement jobId={} contractId={} fileType={} isValid={} failReason={} attempts={} durationMs={}",
            jobId,
            payload.contractId(),
            payload.fileType(),
            jobSuccess,
            abbreviate(jobFailReason),
            attempts,
            System.currentTimeMillis() - startedAt);

        // 최종 검수결과로 잡 DONE 확정 (프론트가 이 값으로 승인/검수중 표시)
        jobService.save(current.withAttempts(attempts).asDone(jobSuccess, jobFailReason));
        return;
      } catch (CustomException e) {
        if (e.getErrorCode() == ErrorCode.TOO_MANY_REQUESTS && attempts < maxAttempts) {
          sleepQuiet(computeBackoffMs(attempts));
          continue;
        }
        log.warn("[AnalysisJobWorker] 레이트리미트 한도 초과 jobId={} attempts={}", jobId, attempts);
        String reason = "너무 많은 요청입니다. 잠시 후 다시 시도해주세요.";
        jobService.save(current.withAttempts(attempts).asFailed(reason));
        escalateContractToManualReview(payload.contractId(), reason, current.createdAt());
        return;
      } catch (Exception e) {
        log.error("[AnalysisJobWorker] 처리 실패 jobId={}: {}", jobId, e.getMessage(), e);
        String reason = "문서 분석 중 오류가 발생했어요. 다시 시도해주세요.";
        jobService.save(current.withAttempts(attempts).asFailed(reason));
        escalateContractToManualReview(payload.contractId(), reason, current.createdAt());
        return;
      }
    }

    String reason = "잠시 후 다시 시도해주세요.";
    jobService.save(jobOpt.get().withAttempts(attempts).asFailed(reason));
    escalateContractToManualReview(payload.contractId(), reason, jobOpt.get().createdAt());
  }

  /**
   * 워커 자체가 실패한 경우 contract 를 관리자 수동 검수로 escalate. DRAFT 에 영구 고립되는 걸 방지. contractId 가 null 이면 (분석 단독
   * 호출) no-op.
   */
  private void escalateContractToManualReview(
      Long contractId, String reason, Instant jobEnqueuedAt) {
    if (contractId == null) {
      return;
    }
    try {
      contractService.markPendingManualReview(contractId, reason, jobEnqueuedAt);
    } catch (Exception ignored) {
      // escalation 실패는 무시 (job 은 이미 failed 처리됨)
    }
  }

  /** 판정 사유 축약. Gemini 응답이 문서 내용을 되풀이해도 로그로 새지 않도록 상한을 둔다. */
  private static String abbreviate(String reason) {
    if (reason == null || reason.isBlank()) {
      return "-";
    }
    String single = reason.replaceAll("\\s+", " ").trim();
    return single.length() <= 120 ? single : single.substring(0, 120) + "...";
  }

  /** 지수 백오프 + 지터: base * 2^(attempt-1) * random(0.5~1.5). thundering herd 방지. */
  private long computeBackoffMs(int attempts) {
    long base = rateLimitBackoffMs * (1L << Math.min(attempts - 1, 4));
    double jitter = 0.5 + Math.random();
    return (long) (base * jitter);
  }

  private void sleepQuiet(long ms) {
    try {
      Thread.sleep(ms);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
