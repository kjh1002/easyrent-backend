package com.easyrent.backend.domain.v1.contract.service;

import com.easyrent.backend.domain.v1.contract.service.AnalysisCacheService.CachedAnalysis;
import com.easyrent.backend.global.alert.AlertLevel;
import com.easyrent.backend.global.alert.SlackNotifier;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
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
  private final SlackNotifier slackNotifier;
  private final ObjectMapper objectMapper = new ObjectMapper();
  private final HttpClient httpClient = HttpClient.newHttpClient();

  public GeminiOcrService(
      AnalysisCacheService analysisCacheService,
      @Qualifier("geminiRpmBucket") Bucket rpmBucket,
      @Qualifier("geminiTpmBucket") Bucket tpmBucket,
      SlackNotifier slackNotifier) {
    this.analysisCacheService = analysisCacheService;
    this.rpmBucket = rpmBucket;
    this.tpmBucket = tpmBucket;
    this.slackNotifier = slackNotifier;
  }

  /**
   * Gemini 연동 실패 알림. 계약서 검수가 통째로 멈추는 장애라 즉시 인지가 필요하다.
   *
   * <p>본문에는 문서 내용·사용자 정보를 넣지 않는다 — 호출 지점과 실패 사유(상태코드/예외메시지)만.
   */
  private void notifyGeminiFailure(String stage, String reason) {
    try {
      slackNotifier.send(
          AlertLevel.EXTERNAL,
          "외부 서비스 실패 — Gemini OCR",
          "Gemini 호출이 실패했습니다. 단계=" + stage + ", 사유=" + reason,
          Map.of("서비스", "gemini", "단계", stage),
          "external:gemini:" + stage);
    } catch (Exception ignored) {
      // 알림 실패가 OCR 흐름을 바꾸면 안 된다.
    }
  }

  /** 파일 유형별 검증 키워드 */
  private static final Map<String, List<String>> VERIFY_KEYWORDS =
      Map.of(
          "lease", List.of("임대차계약서", "임대차", "계약서", "임대인", "임차인"),
          "extension", List.of("계약갱신", "연장", "갱신"),
          "business", List.of("사업자등록증", "사업자"));

  /**
   * 계약서 유효성 검사 프롬프트(개정 2026-06-27): 문서유형 대조 + 백지/무텍스트 거절 + (lease 한정) 월세 150만원↑ 반려. {@code %s} 에 기대
   * 문서유형(lease|extension|business)을 주입해서 쓴다. B2C라 다양한 양식을 폭넓게 인정.
   */
  private static final String SIMPLE_PROMPT =
      """
      너는 한국 부동산·임대 관련 문서 판별기다. 첨부 문서(여러 페이지일 수 있음)에 '기대하는 문서 유형'이 포함돼 있는지 판단해 JSON으로만 답한다.
      다른 서류가 함께 섞여 있어도, 기대 유형 문서가 일부라도 포함돼 있으면 유효로 본다.

      기대 문서 유형(expectedType): %s   (lease | extension | business 중 하나)

      [판정 규칙]
      1. 이미지가 완전히 백지이거나 텍스트가 전혀 없으면 → isValid:false, rejectReason:"문서에서 텍스트를 읽을 수 없어요"
      2. 문서(여러 페이지일 수 있음)의 어느 페이지에도 기대 유형의 핵심 단서가 전혀 없고, 전부 다른 종류의 서류만 있으면 → isValid:false (rejectReason에 실제로 보이는 문서 종류를 짧게 적기)
      3. 일부 페이지에라도 기대 유형의 핵심 단서가 충분히 보이면 → isValid:true, rejectReason:""
         (계약서 외 다른 서류가 함께 첨부돼 있어도 무방하다)
      ※ 금액(월세)에 대한 판단은 하지 않는다. 이 호출은 '문서 종류'만 판별한다.
         고액 월세(150만원↑) 수동검수는 후속 필드추출·대조 단계에서 처리하므로 여기서 금액으로 반려하지 말 것.

      [유형별 핵심 식별 단서] — 일반 사용자가 올리는 다양한 양식을 폭넓게 인정한다. 특정 회사/브랜드 양식이 아니어도 된다.
      - lease (임대차계약서):
        · 제목에 "임대차계약서" / "주택임대차 표준계약서" / "표준임대차계약서" / "(전·월세) 계약서" 등
        · "임대인"·"임차인" 표기
        · "(임대)보증금", "월세" 또는 "차임"·"월(임)대료", "임대차 계약기간(임대기간)", 임차 목적물(주택) 소재지
        · ※ 형식이 매우 다양함을 감안한다: 국토교통부 주택임대차 표준계약서, 민간임대주택 표준양식, 공인중개사 작성 양식, 임대인-임차인 직거래 자필 계약서 등.
      - extension (계약 연장/갱신 확인서):
        · "연장"·"갱신"·"재계약" 문구
        · 기존 계약기간과 변경(연장)된 계약기간 표기
        · 임대인·임차인 서명/날인란
      - business (사업자등록증):
        · 제목에 "사업자등록증"
        · 등록번호(000-00-00000 형식), 상호(법인명)/성명, 대표자
        · 개업연월일, 업태·종목, 발급 "○○세무서장" 또는 "국세청"

      [주의]
      - 여러 서류가 한 파일에 섞여 있는 경우가 흔하다(예: 계약서 + 신분증 + 등기부등본 + 안내문). 다른 서류가 페이지 수로 더 많아도, 기대 유형 문서가 일부라도 포함돼 있으면 true. 페이지 비율(다수결)로 판단하지 않는다.
      - B2C 특성상 손글씨·직거래·도장·일부 가림·스캔 노이즈가 흔하다. 유형 단서가 충분하면 형식이 비정형이어도 true로 한다.
      - 보이지 않는 내용을 추측하지 말고, 실제로 읽히는 텍스트만 근거로 판단한다.

      다음 JSON 형식으로만 답변: {"isValid": true, "rejectReason": ""}""";

  /** 파일 유형별 실패 메시지 */
  private static final Map<String, String> FAIL_MESSAGES =
      Map.of(
          "lease", "임대차 계약서가 아닌 것 같아요. 문서를 다시 확인해주세요.",
          "extension", "계약 연장 확인서가 아닌 것 같아요. 문서를 다시 확인해주세요.",
          "business", "사업자 등록증이 아닌 것 같아요. 문서를 다시 확인해주세요.");

  /** 임대차계약서 자동 대조용 필드 추출 프롬프트(개정 2026-06-27): 보증금/중개사 계좌 혼동 차단 강화. */
  private static final String EXTRACT_LEASE_PROMPT =
      """
      이 임대차계약서 이미지를 보고 아래 항목을 정확히 추출해 JSON으로만 응답해.
      일반 사용자가 다양한 양식(표준계약서·공인중개사 양식·직거래 자필 계약서 등)을 올리므로, 양식이 달라도 '의미' 기준으로 정확히 찾는다. 이 데이터는 '월세 카드 결제' 자동 대조에 쓰이므로 금액·계좌·임대인 식별이 틀리면 결제가 잘못 라우팅된다. 정확도를 최우선으로 한다.

      [추출 항목]
      - landlordName: 임대인의 성명 또는 법인명.
         · 법인이면 "주식회사 OO" 처럼 법인명 전체를 쓴다. 대표자 개인 이름이 아니라 법인명을 적는다.
      - monthlyRent: 월세(차임·월임대료) 금액. 숫자만, 원 단위, 콤마 없이. 없으면 0.
         · 임대보증금·계약금·중도금·잔금·관리비와 절대 혼동하지 말 것.
         · '월세'·'차임'·'월임대료' 칸의 금액만 사용한다. 보증금과 월세가 나란히 있으면 반드시 '월세' 쪽 금액을 고른다.
         · 전세처럼 월세 항목이 없거나 0이면 0으로 둔다.
      - landlordAccountNumber: 임차인이 '월세(임대료)'를 입금하는 임대인 계좌의 계좌번호. 숫자만(하이픈·공백 제거).
         · 보증금 납부 계좌와 월세 납부 계좌가 따로 표기돼 있으면, '월세(임대료)' 납부용 계좌를 우선한다.
         · 예금주가 임대인(또는 임대인 법인)인 계좌를 쓴다. 계좌가 하나만 있으면 그 계좌를 쓴다.
         · 예금주가 임차인인 계좌나 공인중개사 계좌는 쓰지 않는다. 계좌 정보가 없으면 빈 문자열.
      - propertyAddress: 임차 목적물(임대주택)의 주소.
         · 임대할 주택의 소재지를 쓴다. 임대인 주소나 임차인 주소와 혼동하지 않는다.

      [규칙]
      - 읽을 수 없는 항목은 빈 문자열로 둔다(금액은 0). 보이지 않는 값을 추측하지 않는다.
      - 금액과 계좌번호는 콤마·하이픈·공백 없이 숫자만 남긴다.

      형식: {"landlordName":"","monthlyRent":0,"landlordAccountNumber":"","propertyAddress":""}""";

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
        notifyGeminiFailure("extract", "HTTP " + response.statusCode());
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
              rent,
              p.path("landlordAccountNumber").asText("").trim(),
              p.path("propertyAddress").asText("").trim()));
    } catch (CustomException ex) {
      throw ex; // 429 는 워커가 재시도 처리
    } catch (Exception ex) {
      log.warn("[Gemini Extract] 추출 실패: {}", ex.getMessage());
      notifyGeminiFailure("extract", ex.getClass().getSimpleName());
      return Optional.empty();
    }
  }

  /** 자동 대조용 추출 결과. 읽지 못한 값은 빈 문자열/0. */
  public record ExtractedLeaseFields(
      String landlordName,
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
                              Map.of("text", String.format(SIMPLE_PROMPT, fileType)),
                              Map.of(
                                  "inline_data",
                                  Map.of(
                                      "mime_type", mimeType,
                                      "data", base64Data))))),
                  "generationConfig",
                  // 2.5-flash 는 사고(thinking) 토큰을 출력 예산에서 소비한다. 18p 규모 문서는 사고에만
                  // 1,700 토큰 이상 쓰므로 256 이면 답변 JSON 이 잘려(MAX_TOKENS) isValid 를 못 읽고
                  // 무조건 false 로 반려된다. 긴 문서에서도 답변이 끝까지 나오도록 넉넉히 잡는다.
                  Map.of("temperature", 0.1, "maxOutputTokens", 2048)));

      HttpRequest request =
          HttpRequest.newBuilder()
              .uri(URI.create(apiUrl + "?key=" + apiKey))
              .header("Content-Type", "application/json")
              .POST(HttpRequest.BodyPublishers.ofString(requestBody))
              .build();

      HttpResponse<String> response = sendWithRetry(request);

      if (response.statusCode() != 200) {
        // 응답 본문은 상한을 둬서 기록한다(문서 내용이 에코될 여지 + 로그 폭주 방지).
        log.error(
            "[Gemini OCR] API 응답 오류: status={}, body={}",
            response.statusCode(),
            abbreviate(response.body(), 500));
        notifyGeminiFailure("analyze", "HTTP " + response.statusCode());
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
      notifyGeminiFailure("analyze", e.getClass().getSimpleName());
      return new AnalysisResult(false, fileType, fileName, "문서 분석 중 오류가 발생했어요. 다시 시도해주세요.");
    }
  }

  /** 로그용 문자열 축약 — 문서 원문/장문 응답이 로그로 새는 것을 막는다. */
  private static String abbreviate(String value, int max) {
    if (value == null || value.isBlank()) {
      return "-";
    }
    String single = value.replaceAll("\\s+", " ").trim();
    return single.length() <= max ? single : single.substring(0, max) + "...(truncated)";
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

  /**
   * 인라인 미디어 토큰 추정 상한. Gemini는 이미지/PDF를 타일 기반(페이지당 수백 토큰)으로 세므로 수십~수백 페이지여도 십수만 토큰을 넘지 않는다. base64
   * 길이÷4(텍스트 기준)로 잡으면 바이너리가 과대추정돼(4.7MB PDF→~157만) TPM 버킷을 단일 호출로 고갈시킨다. 그래서 미디어분만 이 값으로 캡.
   */
  private static final long MAX_MEDIA_TOKENS = 100_000L;

  /**
   * 프롬프트 + 인라인 미디어 토큰 + 응답 한도를 보수 추정. 미디어는 실제 타일 토큰을 base64 길이가 크게 과대평가하므로 상한을 둔다(레이트리밋 오탐 방지).
   * Google 실측 초과 시엔 API 429를 sendWithRetry가 처리.
   */
  private long estimateTokens(int base64Length) {
    long mediaTokens = Math.min(base64Length / 4L, MAX_MEDIA_TOKENS);
    return 100L /* 프롬프트 */ + mediaTokens + 2048L /* maxOutputTokens (사고 토큰 포함) */;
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
