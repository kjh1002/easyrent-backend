package com.easyrent.backend.global.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 개인정보 마스킹 규칙 회귀 테스트.
 *
 * <p>이 규칙이 조용히 느슨해지면 계좌번호·연락처·이메일이 관리자 화면과 로그에 그대로 노출된다. 화면을 눈으로 확인하지 않는 한 알아채기 어려운 종류의 사고라 값 단위로
 * 고정해 둔다.
 *
 * <p>Spring 컨텍스트나 DB 가 필요 없는 순수 함수 테스트다(CI 에서 항상 실행된다).
 */
@Tag("unit")
class MaskingUtilTest {

  // ── 계좌번호 ──────────────────────────────────────────────────────────────

  @Test
  @DisplayName("계좌번호는 뒤 2자리만 남기고 가린다")
  void maskAccountNumber_leavesOnlyLastTwoDigits() {
    assertThat(MaskingUtil.maskAccountNumber("110123456789")).isEqualTo("****-****-**89");
  }

  @Test
  @DisplayName("계좌번호의 하이픈은 자릿수 계산에서 제외한다")
  void maskAccountNumber_ignoresSeparators() {
    assertThat(MaskingUtil.maskAccountNumber("110-1234-5678"))
        .isEqualTo(MaskingUtil.maskAccountNumber("11012345678"));
  }

  @Test
  @DisplayName("자릿수가 모자라거나 값이 없으면 전부 가린다")
  void maskAccountNumber_hidesEverythingWhenTooShort() {
    assertThat(MaskingUtil.maskAccountNumber("123")).isEqualTo("****");
    assertThat(MaskingUtil.maskAccountNumber("")).isEqualTo("****");
    assertThat(MaskingUtil.maskAccountNumber(null)).isEqualTo("****");
  }

  @Test
  @DisplayName("계좌번호 원본이 결과에 남지 않는다")
  void maskAccountNumber_doesNotLeakOriginal() {
    String masked = MaskingUtil.maskAccountNumber("110123456789");
    assertThat(masked).doesNotContain("1101234567");
  }

  // ── 전화번호 ──────────────────────────────────────────────────────────────

  @Test
  @DisplayName("전화번호는 앞 3자리와 뒤 4자리만 남긴다")
  void maskPhone_leavesPrefixAndSuffix() {
    assertThat(MaskingUtil.maskPhone("01012345678")).isEqualTo("010-****-5678");
    assertThat(MaskingUtil.maskPhone("010-1234-5678")).isEqualTo("010-****-5678");
  }

  @Test
  @DisplayName("전화번호 가운데 4자리는 어떤 형태로도 남지 않는다")
  void maskPhone_hidesMiddleDigits() {
    assertThat(MaskingUtil.maskPhone("01012345678")).doesNotContain("1234");
  }

  @Test
  @DisplayName("전화번호가 없으면 전부 가린다")
  void maskPhone_hidesEverythingWhenBlank() {
    assertThat(MaskingUtil.maskPhone(null)).isEqualTo("***");
    assertThat(MaskingUtil.maskPhone("")).isEqualTo("***");
  }

  // ── 이메일 ────────────────────────────────────────────────────────────────

  @Test
  @DisplayName("이메일은 아이디 앞 2자리만 남기고 도메인은 유지한다")
  void maskEmail_leavesOnlyFirstTwoCharsOfLocalPart() {
    assertThat(MaskingUtil.maskEmail("hongkildong@example.com")).isEqualTo("ho***@example.com");
  }

  @Test
  @DisplayName("아이디가 2자 이하여도 원본이 그대로 드러나지 않는다")
  void maskEmail_handlesShortLocalPart() {
    assertThat(MaskingUtil.maskEmail("a@example.com")).startsWith("a***@");
  }

  @Test
  @DisplayName("이메일 형식이 아니거나 값이 없으면 전부 가린다")
  void maskEmail_hidesEverythingWhenInvalid() {
    assertThat(MaskingUtil.maskEmail(null)).isEqualTo("***");
    assertThat(MaskingUtil.maskEmail("")).isEqualTo("***");
  }
}
