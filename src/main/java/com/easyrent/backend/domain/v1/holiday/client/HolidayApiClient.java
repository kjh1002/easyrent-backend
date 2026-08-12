package com.easyrent.backend.domain.v1.holiday.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

/**
 * 한국천문연구원 특일정보(공휴일) OpenAPI 클라이언트. getRestDeInfo 로 연도별 관공서 공휴일(대체·임시공휴일 포함)을 조회한다.
 *
 * <p>인증키 미설정·네트워크 장애 시 빈 목록을 반환해 동기화를 건너뛴다(주말은 코드로 판정되므로 서비스 지속).
 */
@Slf4j
@Component
public class HolidayApiClient {

  private static final String REST_DE_INFO_PATH = "/getRestDeInfo";
  private static final int NUM_OF_ROWS = 100;
  private static final Duration TIMEOUT = Duration.ofSeconds(10);
  private static final DateTimeFormatter LOCDATE = DateTimeFormatter.ofPattern("yyyyMMdd");

  private final WebClient webClient;
  private final String baseUrl;
  private final String serviceKey;
  private final ObjectMapper objectMapper;

  public HolidayApiClient(
      WebClient.Builder webClientBuilder,
      @Value("${holiday.api.base-url}") String baseUrl,
      @Value("${holiday.api.service-key:}") String serviceKey,
      ObjectMapper objectMapper) {
    this.webClient = webClientBuilder.build();
    this.baseUrl = baseUrl;
    this.serviceKey = serviceKey;
    this.objectMapper = objectMapper;
  }

  /** 해당 연도의 공휴일 목록 조회. 키 미설정/장애 시 빈 목록. */
  public List<HolidayItem> fetchHolidays(int year) {
    if (serviceKey == null || serviceKey.isBlank()) {
      log.info("공휴일 API 인증키 미설정 — {}년 동기화 생략", year);
      return List.of();
    }

    try {
      // Decoding 키의 +, = 는 쿼리에서 각각 공백·구분자로 오해석되므로 %2B/%3D 로 강제 인코딩한다.
      // 이미 인코딩된 URI 를 그대로 넘겨 WebClient 의 재인코딩을 막는다.
      String url =
          baseUrl
              + REST_DE_INFO_PATH
              + "?serviceKey="
              + URLEncoder.encode(serviceKey, StandardCharsets.UTF_8)
              + "&solYear="
              + year
              + "&numOfRows="
              + NUM_OF_ROWS
              + "&_type=json";
      URI uri = URI.create(url);

      String body =
          webClient
              .get()
              .uri(uri)
              .accept(MediaType.APPLICATION_JSON)
              .retrieve()
              .bodyToMono(String.class)
              .block(TIMEOUT);

      return parse(body, year);
    } catch (Exception e) {
      log.warn("공휴일 API 호출 실패 — {}년 동기화 생략: {}", year, e.getMessage());
      return List.of();
    }
  }

  private List<HolidayItem> parse(String body, int year) {
    List<HolidayItem> result = new ArrayList<>();
    if (body == null || body.isBlank()) {
      return result;
    }
    try {
      JsonNode items = objectMapper.readTree(body).path("response").path("body").path("items");
      // totalCount 0 이면 items 가 "" 로 오기도 함 → item 없으면 빈 목록
      JsonNode item = items.path("item");
      if (item.isArray()) {
        for (JsonNode node : item) {
          addItem(result, node);
        }
      } else if (item.isObject()) {
        addItem(result, item);
      }
    } catch (Exception e) {
      log.warn("공휴일 API 응답 파싱 실패 — {}년: {}", year, e.getMessage());
    }
    return result;
  }

  private void addItem(List<HolidayItem> result, JsonNode node) {
    String locdate = node.path("locdate").asText(null);
    if (locdate == null || locdate.isBlank()) {
      return;
    }
    try {
      LocalDate date = LocalDate.parse(locdate, LOCDATE);
      String name = node.path("dateName").asText("");
      result.add(new HolidayItem(date, name));
    } catch (Exception ignored) {
      // 날짜 파싱 실패 건은 건너뜀
    }
  }

  /** 공휴일 1건 (날짜 + 명칭). */
  public record HolidayItem(LocalDate date, String name) {}
}
