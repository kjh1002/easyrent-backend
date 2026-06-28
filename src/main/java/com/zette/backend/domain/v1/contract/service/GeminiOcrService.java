package com.zette.backend.domain.v1.contract.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zette.backend.domain.v1.contract.service.AnalysisCacheService.CachedAnalysis;
import com.zette.backend.global.exception.CustomException;
import com.zette.backend.global.exception.ErrorCode;
import io.github.bucket4j.Bucket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class GeminiOcrService {

  @Value("${gemini.api.key}")
  private String apiKey;

  @Value("${gemini.api.url}")
  private String apiUrl;

  @Value("${gemini.bucket.acquire-timeout-ms:2000}")
  private long acquireTimeoutMs;

  @Value("${gemini.retry.max-attempts:3}")
  private int retryMaxAttempts;

  @Value("${gemini.retry.initial-backoff-ms:1000}")
  private long retryInitialBackoffMs;

  private final AnalysisCacheService analysisCacheService;
  private final Bucket rpmBucket;
  private final Bucket tpmBucket;
  private final ObjectMapper objectMapper = new ObjectMapper();
  private final HttpClient httpClient = HttpClient.newHttpClient();

  public GeminiOcrService(
      AnalysisCacheService analysisCacheService,
      @Qualifier("geminiRpmBucket") Bucket rpmBucket,
      @Qualifier("geminiTpmBucket") Bucket tpmBucket) {
    this.analysisCacheService = analysisCacheService;
    this.rpmBucket = rpmBucket;
    this.tpmBucket = tpmBucket;
  }

  /** 파일 유형별 검증 키워드 */
  private static final Map<String, List<String>> VERIFY_KEYWORDS =
      Map.of(
          "lease", List.of("임대차계약서", "임대차", "계약서", "임대인", "임차인"),
          "extension", List.of("계약갱신", "연장", "갱신"),
          "business", List.of("사업자등록증", "사업자"));

  /** 파일 유형별 프롬프트 (백지만 거절, 텍스트 있으면 통과) */
  private static final String SIMPLE_PROMPT =
      "이 이미지를 분석해주세요.\n"
          + "1. 이미지가 완전히 백지이거나 텍스트가 전혀 없으면 → isValid: false\n"
          + "2. 한 글자라도 텍스트가 감지되면 → isValid: true\n"
          + "다음 JSON 형식으로만 답변: {\"isValid\": true/false, \"rejectReason\": \"실패 시 사유\"}";

  /** 파일 유형별 실패 메시지 */
  private static final Map<String, String> FAIL_MESSAGES =
      Map.of(
          "lease", "임대차 계약서가 아닌 것 같아요. 문서를 다시 확인해주세요.",
          "extension", "계약 연장 확인서가 아닌 것 같아요. 문서를 다시 확인해주세요.",
          "business", "사업자 등록증이 아닌 것 같아요. 문서를 다시 확인해주세요.");

  /** 임대차계약서 자동 대조용 필드 추출 프롬프트. */
  private static final String EXTRACT_LEASE_PROMPT =
      "이 임대차계약서 이미지를 보고 아래 항목을 정확히 추출해 JSON으로만 응답해.\n"
          + "- landlordName: 임대인(임대사업자) 성명\n"
          + "- tenantName: 임차인 성명\n"
          + "- monthlyRent: 월세(월 임대료) 금액. 숫자만(원 단위, 콤마 없이). 없으면 0\n"
          + "- landlordAccountNumber: 임대인 입금 계좌번호. 숫자만\n"
          + "- propertyAddress: 임차 목적물(부동산) 주소\n"
          + "읽을 수 없는 항목은 빈 문자열(금액은 0).\n"
          + "형식: {\"landlordName\":\"\",\"tenantName\":\"\",\"monthlyRent\":0,"
          + "\"landlordAccountNumber\":\"\",\"propertyAddress\":\"\"}";

  /**
   * 임대차계약서에서 핵심 필드를 추출(자동 대조용). 유효성 검사와 별개의 Gemini 호출. 실패/한도초과 시 Optional.empty() → 호출자는 수동 검수로
   * 폴백한다.
   *
   * <p>gemini-2.5-flash 는 thinking 모델이라 thinkingBudget=0 으로 끄지 않으면 JSON 전에 MAX_TOKENS 로 잘린다.
   */
  public Optional<ExtractedLeaseFields> extractLeaseFields(byte[] fileBytes, String mimeType) {
    String base64Data = Base64.getEncoder().encodeToString(fileBytes);
    acquireRateLimit(estimateTokens(base64Data.length()) + 512);
    try {
      String requestBody =
          objectMapper.writeValueAsString(
              Map.of(
                  "contents",
                  List.of(
                      Map.of(
                          "parts",
                          List.of(
                              Map.of("text", EXTRACT_LEASE_PROMPT),
                              Map.of(
                                  "inline_data",
                                  Map.of("mime_type", mimeType, "data", base64Data))))),
                  "generationConfig",
                  Map.of(
                      "temperature",
                      0.1,
                      "maxOutputTokens",
                      512,
                      "responseMimeType",
                      "application/json",
                      "thinkingConfig",
                      Map.of("thinkingBudget", 0))));

      HttpRequest request =
          HttpRequest.newBuilder()
              .uri(URI.create(apiUrl + "?key=" + apiKey))
              .header("Content-Type", "application/json")
              .POST(HttpRequest.BodyPublishers.ofString(requestBody))
              .build();

      HttpResponse<String> response = sendWithRetry(request);
      if (response.statusCode() != 200) {
        log.warn("[Gemini Extract] non-200 status={}", response.statusCode());
        return Optional.empty();
      }
      String text =
          objectMapper
              .readTree(response.body())
              .path("candidates")
              .path(0)
              .path("content")
              .path("parts")
              .path(0)
              .path("text")
              .asText("");
      int s = text.indexOf('{');
      int e = text.lastIndexOf('}');
      if (s < 0 || e <= s) return Optional.empty();
      JsonNode p = objectMapper.readTree(text.substring(s, e + 1));
      long rent;
      JsonNode rentNode = p.path("monthlyRent");
      if (rentNode.isNumber()) {
        rent = rentNode.asLong(0);
      } else {
        String digits = rentNode.asText("").replaceAll("[^0-9]", "");
        rent = digits.isEmpty() ? 0L : Long.parseLong(digits);
      }
      return Optional.of(
          new ExtractedLeaseFields(
              p.path("landlordName").asText("").trim(),
              p.path("tenantName").asText("").trim(),
              rent,
              p.path("landlordAccountNumber").asText("").trim(),
              p.path("propertyAddress").asText("").trim()));
    } catch (CustomException ex) {
      throw ex; // 429 는 워커가 재시도 처리
    } catch (Exception ex) {
      log.warn("[Gemini Extract] 추출 실패: {}", ex.getMessage());
      return Optional.empty();
    }
  }

  /** 자동 대조용 추출 결과. 읽지 못한 값은 빈 문자열/0. */
  public record ExtractedLeaseFields(
      String landlordName,
      String tenantName,
      long monthlyRent,
      String landlordAccountNumber,
      String propertyAddress) {}

  /** raw bytes 진입점 — 비동기 워커가 이 메서드를 호출. */
  public AnalysisResult analyzeBytes(
      byte[] fileBytes, String fileName, String mimeType, String fileType) {
    String fileHash = analysisCacheService.hash(fileBytes);

    Optional<CachedAnalysis> cached = analysisCacheService.lookup(fileHash, fileType);
    if (cached.isPresent()) {
      CachedAnalysis hit = cached.get();
      return new AnalysisResult(hit.success(), fileType, fileName, hit.failReason());
    }

    String base64Data = Base64.getEncoder().encodeToString(fileBytes);
    long estimatedTokens = estimateTokens(base64Data.length());

    // 듀얼 버킷 acquire - timeout 내 못 얻으면 429 로 즉시 반환
    acquireRateLimit(estimatedTokens);

    try {
      String requestBody =
          objectMapper.writeValueAsString(
              Map.of(
                  "contents",
                  List.of(
                      Map.of(
                          "parts",
                          List.of(
                              Map.of("text", SIMPLE_PROMPT),
                              Map.of(
                                  "inline_data",
                                  Map.of(
                                      "mime_type", mimeType,
                                      "data", base64Data))))),
                  "generationConfig",
                  Map.of("temperature", 0.1, "maxOutputTokens", 256)));

      HttpRequest request =
          HttpRequest.newBuilder()
              .uri(URI.create(apiUrl + "?key=" + apiKey))
              .header("Content-Type", "application/json")
              .POST(HttpRequest.BodyPublishers.ofString(requestBody))
              .build();

      HttpResponse<String> response = sendWithRetry(request);

      if (response.statusCode() != 200) {
        log.error(
            "[Gemini OCR] API 응답 오류: status={}, body={}", response.statusCode(), response.body());
        return new AnalysisResult(false, fileType, fileName, "문서 분석 중 오류가 발생했어요. 다시 시도해주세요.");
      }

      // 응답 파싱
      JsonNode root = objectMapper.readTree(response.body());
      String text =
          root.path("candidates")
              .path(0)
              .path("content")
              .path("parts")
              .path(0)
              .path("text")
              .asText("");

      // JSON 결과 추출
      boolean isValid = false;
      String rejectReason = "";

      // JSON 파싱 시도
      int jsonStart = text.indexOf('{');
      int jsonEnd = text.lastIndexOf('}');
      if (jsonStart >= 0 && jsonEnd > jsonStart) {
        try {
          JsonNode parsed = objectMapper.readTree(text.substring(jsonStart, jsonEnd + 1));
          isValid = parsed.path("isValid").asBoolean(false);
          rejectReason = parsed.path("rejectReason").asText("");
        } catch (Exception ignored) {
          // JSON 파싱 실패 시 키워드 폴백
        }
      }

      // JSON 파싱 실패 시 키워드 검색 폴백
      if (!isValid && rejectReason.isEmpty()) {
        List<String> keywords =
            VERIFY_KEYWORDS.getOrDefault(fileType, VERIFY_KEYWORDS.get("lease"));
        isValid = keywords.stream().anyMatch(text::contains);
      }

      // Gemini가 준 rejectReason 우선, 없으면 기본 메시지
      String failReason =
          isValid
              ? null
              : (!rejectReason.isEmpty()
                  ? rejectReason
                  : FAIL_MESSAGES.getOrDefault(fileType, "문서를 확인할 수 없어요."));

      analysisCacheService.store(fileHash, fileType, new CachedAnalysis(isValid, failReason));

      return new AnalysisResult(isValid, fileType, fileName, failReason);

    } catch (CustomException e) {
      // 레이트리미트(429) 는 클라이언트에 그대로 전달
      throw e;
    } catch (Exception e) {
      log.error("[Gemini OCR] 분석 실패: {}", e.getMessage(), e);
      return new AnalysisResult(false, fileType, fileName, "문서 분석 중 오류가 발생했어요. 다시 시도해주세요.");
    }
  }

  /** 듀얼 버킷 acquire. timeout 내 미획득 시 429 + Retry-After. */
  private void acquireRateLimit(long tokens) {
    long timeoutNanos = acquireTimeoutMs * 1_000_000L;
    try {
      if (!rpmBucket.asBlocking().tryConsume(1, timeoutNanos)) {
        log.warn("[Gemini OCR] RPM bucket 고갈 timeoutMs={}", acquireTimeoutMs);
        throwTooManyRequests(estimateRetryAfterSeconds(rpmBucket));
      }
      if (!tpmBucket.asBlocking().tryConsume(tokens, timeoutNanos)) {
        log.warn("[Gemini OCR] TPM bucket 고갈 tokens={} timeoutMs={}", tokens, acquireTimeoutMs);
        throwTooManyRequests(estimateRetryAfterSeconds(tpmBucket));
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new CustomException(ErrorCode.INTERNAL_SERVER_ERROR);
    }
  }

  /** 429/5xx 발생 시 지수 백오프로 재시도, Retry-After 헤더 우선. */
  private HttpResponse<String> sendWithRetry(HttpRequest request)
      throws java.io.IOException, InterruptedException {
    HttpResponse<String> response = null;
    long backoffMs = retryInitialBackoffMs;
    for (int attempt = 1; attempt <= retryMaxAttempts; attempt++) {
      response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
      int code = response.statusCode();
      if (code != 429 && code < 500) {
        return response;
      }
      if (attempt == retryMaxAttempts) {
        return response;
      }
      long waitMs =
          response
              .headers()
              .firstValue("Retry-After")
              .map(this::parseRetryAfterMs)
              .orElse(backoffMs);
      log.warn(
          "[Gemini OCR] 일시 오류 status={}, attempt={}/{} - {}ms 후 재시도",
          code,
          attempt,
          retryMaxAttempts,
          waitMs);
      Thread.sleep(waitMs);
      backoffMs *= 2;
    }
    return response;
  }

  private long parseRetryAfterMs(String header) {
    try {
      return Long.parseLong(header.trim()) * 1000L;
    } catch (NumberFormatException e) {
      return retryInitialBackoffMs;
    }
  }

  /** 인라인 미디어 토큰 추정 상한. Gemini는 이미지/PDF를 타일 기반(페이지당 수백 토큰)으로 세므로
   * 수십~수백 페이지여도 십수만 토큰을 넘지 않는다. base64 길이÷4(텍스트 기준)로 잡으면 바이너리가
   * 과대추정돼(4.7MB PDF→~157만) TPM 버킷을 단일 호출로 고갈시킨다. 그래서 미디어분만 이 값으로 캡. */
  private static final long MAX_MEDIA_TOKENS = 100_000L;

  /** 프롬프트 + 인라인 미디어 토큰 + 응답 한도를 보수 추정. 미디어는 실제 타일 토큰을 base64 길이가 크게
   * 과대평가하므로 상한을 둔다(레이트리밋 오탐 방지). Google 실측 초과 시엔 API 429를 sendWithRetry가 처리. */
  private long estimateTokens(int base64Length) {
    long mediaTokens = Math.min(base64Length / 4L, MAX_MEDIA_TOKENS);
    return 100L /* 프롬프트 */ + mediaTokens + 256L /* maxOutputTokens */;
  }

  private long estimateRetryAfterSeconds(Bucket bucket) {
    long nanos = bucket.estimateAbilityToConsume(1).getNanosToWaitForRefill();
    return Math.max(1L, nanos / 1_000_000_000L);
  }

  private void throwTooManyRequests(long retryAfterSeconds) {
    Map<String, Object> data = new HashMap<>();
    data.put("retryAfter", (int) retryAfterSeconds);
    throw new CustomException(ErrorCode.TOO_MANY_REQUESTS, data);
  }

  /** 분석 결과 DTO */
  public record AnalysisResult(
      boolean success, String fileType, String fileName, String failReason) {}
}
