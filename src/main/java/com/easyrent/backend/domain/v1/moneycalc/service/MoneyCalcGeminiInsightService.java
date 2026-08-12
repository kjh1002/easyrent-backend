package com.easyrent.backend.domain.v1.moneycalc.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.bucket4j.Bucket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * MoneyCalc 리포트의 자금 흐름 라벨/코멘트를 Gemini로 생성.
 *
 * <p>실패하면 빈 Optional 반환 — 호출자는 rule-based 폴백을 사용. UI의 chip 톤 매핑(안정적/보통/주의)을 깨지 않도록 fixedStatus는 셋 중
 * 하나로만 허용한다.
 */
@Service
@Slf4j
public class MoneyCalcGeminiInsightService {

  private static final List<String> ALLOWED_STATUSES = List.of("안정적", "보통", "주의");

  @Value("${gemini.api.key}")
  private String apiKey;

  @Value("${gemini.api.url}")
  private String apiUrl;

  @Value("${gemini.bucket.acquire-timeout-ms:2000}")
  private long acquireTimeoutMs;

  @Value("${moneycalc.gemini.timeout-ms:8000}")
  private long timeoutMs;

  private final Bucket rpmBucket;
  private final Bucket tpmBucket;
  private final ObjectMapper objectMapper = new ObjectMapper();
  private final HttpClient httpClient = HttpClient.newHttpClient();

  public MoneyCalcGeminiInsightService(
      @Qualifier("geminiRpmBucket") Bucket rpmBucket,
      @Qualifier("geminiTpmBucket") Bucket tpmBucket) {
    this.rpmBucket = rpmBucket;
    this.tpmBucket = tpmBucket;
  }

  /** Gemini 호출. 실패/타임아웃/한도초과 시 Optional.empty(). */
  public Optional<Insight> generate(InsightInput input) {
    if (!acquireRateLimit()) {
      log.warn("[MoneyCalcGemini] rate-limit bucket 고갈 — 폴백");
      return Optional.empty();
    }
    try {
      String prompt = buildPrompt(input);
      String body =
          objectMapper.writeValueAsString(
              Map.of(
                  "contents",
                  List.of(Map.of("parts", List.of(Map.of("text", prompt)))),
                  "generationConfig",
                  Map.of(
                      "temperature",
                      0.6,
                      "maxOutputTokens",
                      512,
                      "responseMimeType",
                      "application/json",
                      // gemini-2.5-flash 는 thinking 모델 — 끄지 않으면 출력 토큰을 내부 추론에
                      // 소진해 JSON 전에 MAX_TOKENS 로 잘린다. 단순 구조화 출력엔 thinking 불필요.
                      "thinkingConfig",
                      Map.of("thinkingBudget", 0))));

      HttpRequest request =
          HttpRequest.newBuilder()
              .uri(URI.create(apiUrl + "?key=" + apiKey))
              .timeout(Duration.ofMillis(timeoutMs))
              .header("Content-Type", "application/json")
              .POST(HttpRequest.BodyPublishers.ofString(body))
              .build();

      HttpResponse<String> response =
          httpClient.send(request, HttpResponse.BodyHandlers.ofString());
      if (response.statusCode() != 200) {
        log.warn(
            "[MoneyCalcGemini] non-200 status={}, body={}",
            response.statusCode(),
            truncate(response.body(), 300));
        return Optional.empty();
      }

      JsonNode root = objectMapper.readTree(response.body());
      String text =
          root.path("candidates")
              .path(0)
              .path("content")
              .path("parts")
              .path(0)
              .path("text")
              .asText("");

      int jsonStart = text.indexOf('{');
      int jsonEnd = text.lastIndexOf('}');
      if (jsonStart < 0 || jsonEnd <= jsonStart) {
        return Optional.empty();
      }
      JsonNode parsed = objectMapper.readTree(text.substring(jsonStart, jsonEnd + 1));
      String fixedStatus = parsed.path("fixedStatus").asText("").trim();
      String headline = parsed.path("fixedStatusHeadline").asText("").trim();
      String comment = parsed.path("comment").asText("").trim();

      if (!ALLOWED_STATUSES.contains(fixedStatus) || comment.isEmpty() || headline.isEmpty()) {
        log.warn(
            "[MoneyCalcGemini] 응답 형식 불일치 fixedStatus={} headlineLen={} commentLen={}",
            fixedStatus,
            headline.length(),
            comment.length());
        return Optional.empty();
      }
      if (comment.length() > 480) comment = comment.substring(0, 480);
      if (headline.length() > 60) headline = headline.substring(0, 60);
      return Optional.of(new Insight(fixedStatus, headline, comment));
    } catch (Exception e) {
      log.warn("[MoneyCalcGemini] 호출 실패: {}", e.getMessage());
      return Optional.empty();
    }
  }

  /** 1요청 + 보수적 토큰량을 한 번에 차감. 둘 중 하나라도 즉시 못 얻으면 false. 블로킹 안 함. */
  private boolean acquireRateLimit() {
    if (!rpmBucket.tryConsume(1)) return false;
    return tpmBucket.tryConsume(1500);
  }

  private static String buildPrompt(InsightInput in) {
    return """
        너는 한국어 가계부 코치다. 아래 한 달치 가계 데이터를 보고 JSON으로만 응답.

        반환 필드:
        1) "fixedStatus" — UI 색상 매핑용 라벨, 반드시 "안정적" | "보통" | "주의" 중 하나.
           기준: 고정비율 ≤30%% → 안정적, ≤50%% → 보통, 그 외 → 주의 (남은 돈이 음수면 한 단계 강하게).
        2) "fixedStatusHeadline" — 메인 배너 한 줄 문구(20자 내외). 라벨에 어울리는 완성된 문장.
           예시:
             안정적 → "안정적 자금 흐름이에요" / "여유 있는 한 달이에요"
             보통   → "일반적인 자금 흐름이에요" / "괜찮은 흐름이에요"
             주의   → "주의하셔야 돼요" / "이번 달은 빠듯해요"
           수치를 그대로 읽지 말고 자연스럽게.
        3) "comment" — 인사이트 한 줄(80자 내외). 친근한 말투(~예요/이에요).
           아래 전체 지출 항목을 종합적으로 보고, 두드러진 패턴(특정 카테고리 비중이 크다/적금이 많거나 적다/구독·통신처럼
           쉽게 줄일 수 있는 고정지출이 큰지 등) 하나를 골라서 짚어주기. 단순 "지출이 크네요" 같은 일반론 금지.
           수치를 직접 읽기보다 의미를 해석해서 전달. 잔소리톤 금지.

        데이터:
        - 월급: %d원, 남은 돈: %d원, 고정비율: %d%%
        - 가장 큰 지출 카테고리: %s (%d원)
        - 월세: %d원
        - 관리비: %d원
        - 보험: %d원
        - 통신비: %d원
        - 구독료: %d원
        - 교통비: %d원
        - 식비: %d원
        - 적금/청약: %d원

        형식: {"fixedStatus":"안정적","fixedStatusHeadline":"...","comment":"..."}
        """
        .formatted(
            in.salary,
            in.remaining,
            in.fixedRatio,
            in.topExpenseLabel,
            in.topExpenseAmount,
            in.rent,
            in.maintenance,
            in.insurance,
            in.communication,
            in.subscription,
            in.transport,
            in.food,
            in.savings);
  }

  private static String truncate(String s, int n) {
    return s == null ? null : (s.length() <= n ? s : s.substring(0, n) + "...");
  }

  public record InsightInput(
      long salary,
      long fixedAmount,
      int fixedRatio,
      String topExpenseLabel,
      long topExpenseAmount,
      long rent,
      long maintenance,
      long insurance,
      long communication,
      long subscription,
      long transport,
      long food,
      long savings,
      long remaining) {}

  public record Insight(String fixedStatus, String fixedStatusHeadline, String comment) {}
}
