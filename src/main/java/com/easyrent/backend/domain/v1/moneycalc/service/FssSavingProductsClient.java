package com.easyrent.backend.domain.v1.moneycalc.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 금감원 금융상품통합비교공시 OpenAPI - 적금상품 클라이언트.
 *
 * <p>응답은 baseList(상품 기본정보)와 optionList(만기/금리 옵션)이 분리되어 있어, fin_prdt_cd로 join 후 만기별로 풀어 메모리 캐시에
 * 보관한다. 캐시 TTL 24시간. 운영자 인증키가 비어 있으면 외부 호출을 시도하지 않고 빈 리스트만 반환하여 운영 중단을 방지한다.
 */
@Component
@Slf4j
public class FssSavingProductsClient {

  @Value("${fss.api.key:}")
  private String apiKey;

  @Value("${fss.api.savings-url:http://finlife.fss.or.kr/finlifeapi/savingProductsSearch.json}")
  private String apiUrl;

  /** 호출할 권역코드 (현재 은행만. 저축은행 030300 은 추후 추가 검토). */
  private static final List<String> TOP_FIN_GRP_NOS = List.of("020000");

  private static final Duration CACHE_TTL = Duration.ofHours(24);

  private final ObjectMapper objectMapper = new ObjectMapper();
  private final HttpClient httpClient =
      HttpClient.newBuilder()
          .connectTimeout(Duration.ofSeconds(10))
          .followRedirects(HttpClient.Redirect.NORMAL)
          .build();

  /** 만기별로 풀어둔 적금 상품 엔트리 (한 상품에 여러 만기가 있으면 각각 별도 entry) */
  public record Entry(
      String finPrdtCd,
      String korCoNm,
      String finPrdtNm,
      String joinWay,
      String spclCnd,
      int saveTrm,
      double intrRate,
      double intrRate2,
      String rsrvTypeNm,
      String intrRateTypeNm) {}

  private volatile List<Entry> cache = List.of();
  private volatile Instant cachedAt = Instant.MIN;

  public synchronized List<Entry> getEntries() {
    if (Duration.between(cachedAt, Instant.now()).compareTo(CACHE_TTL) < 0 && !cache.isEmpty()) {
      return cache;
    }
    if (apiKey == null || apiKey.isBlank()) {
      log.warn("[FSS] api key is empty — savings products will be empty until configured");
      cachedAt = Instant.now();
      cache = List.of();
      return cache;
    }
    try {
      List<Entry> fresh = fetchAllPagesAndJoin();
      cache = fresh;
      cachedAt = Instant.now();
      log.info("[FSS] savings cache refreshed: {} entries", fresh.size());
    } catch (Exception e) {
      log.warn(
          "[FSS] failed to refresh savings cache, keeping previous ({} entries): {}",
          cache.size(),
          e.getMessage());
    }
    return cache;
  }

  private List<Entry> fetchAllPagesAndJoin() throws Exception {
    Map<String, JsonNode> bases = new HashMap<>(); // fin_prdt_cd → base
    List<JsonNode> options = new ArrayList<>();

    for (String topFinGrpNo : TOP_FIN_GRP_NOS) {
      int page = 1;
      int max = 1;
      do {
        JsonNode result = callPage(topFinGrpNo, page);
        if (result == null) break;
        JsonNode baseList = result.path("baseList");
        JsonNode optionList = result.path("optionList");
        if (baseList.isArray()) {
          for (JsonNode b : baseList) {
            String code = b.path("fin_prdt_cd").asText("");
            if (!code.isBlank()) bases.put(code, b);
          }
        }
        if (optionList.isArray()) {
          for (JsonNode o : optionList) options.add(o);
        }
        max = result.path("max_page_no").asInt(page);
        page++;
      } while (page <= max);
    }

    List<Entry> out = new ArrayList<>();
    for (JsonNode opt : options) {
      String code = opt.path("fin_prdt_cd").asText("");
      JsonNode base = bases.get(code);
      if (base == null) continue;

      int saveTrm = parseIntSafe(opt.path("save_trm").asText("0"));
      double rate = opt.path("intr_rate").asDouble(0.0);
      double rate2 = opt.path("intr_rate2").asDouble(rate);

      out.add(
          new Entry(
              code,
              base.path("kor_co_nm").asText(""),
              base.path("fin_prdt_nm").asText(""),
              base.path("join_way").asText(""),
              base.path("spcl_cnd").asText(""),
              saveTrm,
              rate,
              rate2,
              opt.path("rsrv_type_nm").asText(""),
              opt.path("intr_rate_type_nm").asText("")));
    }
    return out;
  }

  private JsonNode callPage(String topFinGrpNo, int pageNo) throws Exception {
    String url = apiUrl + "?auth=" + apiKey + "&topFinGrpNo=" + topFinGrpNo + "&pageNo=" + pageNo;
    HttpRequest req =
        HttpRequest.newBuilder().uri(URI.create(url)).timeout(Duration.ofSeconds(15)).GET().build();
    HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
    if (resp.statusCode() != 200) {
      log.warn(
          "[FSS] non-200 from savings api: status={} body={}",
          resp.statusCode(),
          abbreviate(resp.body()));
      return null;
    }
    JsonNode root = objectMapper.readTree(resp.body());
    JsonNode result = root.path("result");
    String errCd = result.path("err_cd").asText("");
    if (!errCd.isEmpty() && !"000".equals(errCd)) {
      log.warn("[FSS] api error err_cd={} msg={}", errCd, result.path("err_msg").asText(""));
      return null;
    }
    return result;
  }

  private static int parseIntSafe(String s) {
    try {
      return Integer.parseInt(s);
    } catch (Exception e) {
      return 0;
    }
  }

  private static String abbreviate(String s) {
    if (s == null) return "";
    return s.length() > 200 ? s.substring(0, 200) + "…" : s;
  }
}
