package com.easyrent.backend.global.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * refresh token 해시 저장 규칙 회귀 테스트.
 *
 * <p>저장은 해시로, 검증은 "제시된 원문을 같은 방식으로 해시해 대조"로 이뤄진다. 해시 방식이 바뀌면 저장된 값과 새로 계산한 값이 어긋나 <b>모든 사용자가
 * 로그아웃</b>되고, 반대로 해시가 원문을 그대로 돌려주게 되면 DB 유출 시 토큰이 그대로 노출된다. 둘 다 배포 후에야 드러나므로 값 단위로 고정한다.
 *
 * <p>Spring 컨텍스트나 DB 가 필요 없는 순수 함수 테스트다.
 */
@Tag("unit")
class TokenHashUtilTest {

  @Test
  @DisplayName("같은 입력은 항상 같은 해시를 낸다(검증이 성립하는 전제)")
  void sha256Hex_isDeterministic() {
    String token = "eyJhbGciOiJIUzI1NiJ9.sample.refresh-token";
    assertThat(TokenHashUtil.sha256Hex(token)).isEqualTo(TokenHashUtil.sha256Hex(token));
  }

  @Test
  @DisplayName("다른 입력은 다른 해시를 낸다")
  void sha256Hex_differsForDifferentInput() {
    assertThat(TokenHashUtil.sha256Hex("token-a")).isNotEqualTo(TokenHashUtil.sha256Hex("token-b"));
  }

  @Test
  @DisplayName("결과는 원문을 담지 않는다(저장값에서 토큰을 복원할 수 없어야 한다)")
  void sha256Hex_doesNotContainOriginal() {
    String token = "super-secret-refresh-token";
    assertThat(TokenHashUtil.sha256Hex(token)).doesNotContain(token);
  }

  @Test
  @DisplayName("SHA-256 hex 형식(64자 소문자 16진수)을 유지한다")
  void sha256Hex_hasFixedHexFormat() {
    assertThat(TokenHashUtil.sha256Hex("anything")).hasSize(64).matches("[0-9a-f]{64}");
  }

  @Test
  @DisplayName("알려진 입력의 해시값이 바뀌지 않는다(알고리즘 교체 감지)")
  void sha256Hex_matchesKnownVector() {
    // SHA-256("abc") — 표준 테스트 벡터. 이 값이 달라지면 해시 방식이 바뀐 것이고,
    // 그대로 배포하면 기존에 저장된 모든 refresh token 이 검증에 실패한다.
    assertThat(TokenHashUtil.sha256Hex("abc"))
        .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
  }

  @Test
  @DisplayName("null 은 null 로 돌려준다(로그아웃 등 미설정 상태를 그대로 표현)")
  void sha256Hex_returnsNullForNull() {
    assertThat(TokenHashUtil.sha256Hex(null)).isNull();
  }
}
