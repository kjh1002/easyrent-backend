package com.easyrent.backend.domain.v1.gasbill.service;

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
 * 가스비 예측 화면의 코멘트 한 줄을 Gemini로 생성.
 *
 * <p>예측 금액은 결정적 모델({@link GasBillPredictor})이 계산하고, 여기서는 그 결과를 사람이 읽기 좋은 코멘트 한 줄로 풀어준다.
 * 프론트(BannerGasBill 등)는 status/headline 없이 코멘트만 노출하므로 comment 한 필드만 반환한다. 실패 시 빈 Optional → 호출자가
 * 폴백(코멘트 없이 저장).
 *
 * <p>moneycalc 인사이트와 동일한 Gemini 레이트리미터 버킷을 공유한다.
 */
@Service
@Slf4j
public class GasBillGeminiInsightService {

  @Value("${gemini.api.key}")
  private String apiKey;

  @Value("${gemini.api.url}")
  private String apiUrl;

  @Value("${gasbill.gemini.timeout-ms:8000}")
  private long timeoutMs;

  private final Bucket rpmBucket;
  private final Bucket tpmBucket;
  private final ObjectMapper objectMapper = new ObjectMapper();
  private final HttpClient httpClient = HttpClient.newHttpClient();

  public GasBillGeminiInsightService(
      @Qualifier("geminiRpmBucket") Bucket rpmBucket,
      @Qualifier("geminiTpmBucket") Bucket tpmBucket) {
    this.rpmBucket = rpmBucket;
    this.tpmBucket = tpmBucket;
  }

  /** Gemini 호출. 성공 시 절약 팁 2개, 실패/타임아웃/한도초과 시 Optional.empty(). */
  public Optional<List<String>> generateTips(InsightInput input) {
    if (!acquireRateLimit()) {
      log.warn("[GasBillGemini] rate-limit bucket 고갈 — 폴백");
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
            "[GasBillGemini] non-200 status={}, body={}",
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
      JsonNode tipsNode = parsed.path("tips");
      List<String> tips = new java.util.ArrayList<>();
      if (tipsNode.isArray()) {
        for (JsonNode t : tipsNode) {
          String s = t.asText("").trim();
          if (!s.isEmpty()) tips.add(s.length() > 120 ? s.substring(0, 120) : s);
        }
      }
      if (tips.size() < 2) {
        log.warn("[GasBillGemini] tips 부족 size={}", tips.size());
        return Optional.empty();
      }
      // 정확히 2개만 사용.
      return Optional.of(tips.subList(0, 2));
    } catch (Exception e) {
      log.warn("[GasBillGemini] 호출 실패: {}", e.getMessage());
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
        너는 한국어 생활비 코치다. 아래 도시가스 요금 데이터를 보고 JSON으로만 응답.

        "tips" — 가스비 절약 팁 정확히 2개(문자열 배열). 각 팁은 짧고 깔끔한 한 문장(35자 내외).
        규칙:
        - 인사말("안녕하세요"·"고객님")·서론·데이터 설명 금지. 순수하게 실천 팁 문장만.
        - 가능하면 구체적 행동/수치 포함. 예: "온수 온도를 40도로 낮추면 월 3,000원 절약돼요",
          "외출 시엔 평소보다 2-3도 낮게 설정하는 게 효율적이에요".
        - 계절 맥락(겨울 난방 급증/여름 최저 등)을 반영. 말투는 ~예요/이에요.
        - 두 팁은 서로 다른 내용. 잔소리톤 금지.

        데이터:
        - %s: %d원
        - %s: %d원
        - %s: %d원 (직전 달)
        - 예측 대상 %s: %d원
        - 직전 달 대비 변화: %d원

        형식: {"tips":["팁1","팁2"]}
        """
        .formatted(
            in.month1,
            in.amount1,
            in.month2,
            in.amount2,
            in.month3,
            in.amount3,
            in.predictedMonth,
            in.predictedAmount,
            in.diffFromLast);
  }

  private static String truncate(String s, int n) {
    return s == null ? null : (s.length() <= n ? s : s.substring(0, n) + "...");
  }

  public record InsightInput(
      String month1,
      long amount1,
      String month2,
      long amount2,
      String month3,
      long amount3,
      String predictedMonth,
      long predictedAmount,
      long diffFromLast) {}
}
