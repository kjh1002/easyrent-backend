package com.easyrent.backend.global.config;

import static org.assertj.core.api.Assertions.assertThat;

import com.easyrent.backend.domain.v1.contract.dto.response.ContractFileViewUrlResponse;
import com.easyrent.backend.domain.v1.payment.dto.response.PaymentDetailResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Date;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class JacksonKstTest {

  private final ObjectMapper mapper = new JacksonConfig().objectMapper();

  @Test
  @DisplayName("응답 시각은 모두 한국시간(+09:00)으로 직렬화된다")
  void serializesKst() throws Exception {
    PaymentDetailResponse detail = new PaymentDetailResponse();
    detail.setApprovedAt(LocalDateTime.of(2026, 11, 3, 15, 15, 26));
    assertThat(mapper.writeValueAsString(detail)).contains("\"2026-11-03T15:15:26+09:00\"");

    Instant instant = Instant.parse("2026-11-03T06:15:26Z");
    ContractFileViewUrlResponse view =
        ContractFileViewUrlResponse.builder().viewUrl("u").expiresAt(Date.from(instant)).build();
    assertThat(mapper.writeValueAsString(view)).contains("\"2026-11-03T15:15:26+09:00\"");

    assertThat(mapper.writeValueAsString(Map.of("at", Date.from(instant))))
        .contains("2026-11-03T15:15:26");
  }
}
