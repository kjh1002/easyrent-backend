package com.easyrent.backend.domain.v1.payment.enums;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 은행명 → 금결원 코드 매핑 회귀 테스트.
 *
 * <p>매핑 키는 프론트 은행 선택 목록(banks.js)의 label 그대로다 — 여기서 어긋나면 이체 등록이 TRANSFER_BANK_UNSUPPORTED 로 전부
 * 막히거나, 더 나쁘게는 잘못된 기관 코드로 이체가 나간다. 값 단위로 고정해 둔다.
 *
 * <p>Spring 컨텍스트나 DB 가 필요 없는 순수 테스트다.
 */
@Tag("unit")
class ReceiverBankCodeTest {

  @Test
  @DisplayName("주요 은행 라벨이 금결원 코드로 매핑된다")
  void mapsMajorBanks() {
    assertThat(ReceiverBankCode.findCode("KB국민은행")).contains("004");
    assertThat(ReceiverBankCode.findCode("신한은행")).contains("088");
    assertThat(ReceiverBankCode.findCode("우리은행")).contains("020");
    assertThat(ReceiverBankCode.findCode("KEB하나은행")).contains("081");
    assertThat(ReceiverBankCode.findCode("농협은행")).contains("011");
    assertThat(ReceiverBankCode.findCode("기업은행")).contains("003");
    assertThat(ReceiverBankCode.findCode("카카오뱅크")).contains("090");
    assertThat(ReceiverBankCode.findCode("토스뱅크")).contains("092");
    assertThat(ReceiverBankCode.findCode("케이뱅크")).contains("089");
  }

  @Test
  @DisplayName("모든 매핑 코드는 3자리 숫자다 — 빅스 API 제약")
  void allCodesAreThreeDigitNumbers() {
    assertThat(Arrays.stream(ReceiverBankCode.values()))
        .allSatisfy(v -> assertThat(v.getCode()).matches("\\d{3}"));
  }

  @Test
  @DisplayName("은행명 앞뒤 공백은 무시한다")
  void trimsBankName() {
    assertThat(ReceiverBankCode.findCode(" 신한은행 ")).contains("088");
  }

  @Test
  @DisplayName("미매핑/빈 은행명은 empty — 호출부에서 TRANSFER_BANK_UNSUPPORTED 로 차단된다")
  void unknownBankReturnsEmpty() {
    assertThat(ReceiverBankCode.findCode("우리투자증권")).isEmpty(); // 코드 미확정으로 의도적 제외
    assertThat(ReceiverBankCode.findCode("존재하지않는은행")).isEmpty();
    assertThat(ReceiverBankCode.findCode(null)).isEmpty();
  }
}
