package com.easyrent.backend.global.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 가입/계정찾기/복구의 SMS 인증 증명은 VERIFY 토큰만 인정한다 — 같은 키로 서명된 ACCESS 토큰으로 우회 불가. */
@Tag("unit")
class VerifyTokenTypeTest {

  private final JwtTokenProvider jwt =
      new JwtTokenProvider(
          "test-secret-key-for-verify-token-type-check-0123456789", 3600000, 604800000);

  @Test
  void onlyVerifyTokenIsAccepted() {
    assertThat(jwt.isVerifyToken(jwt.createVerifyToken("01012345678"))).isTrue();
    assertThat(jwt.isVerifyToken(jwt.createAccessToken(1L, "a@b.c", "USER", false))).isFalse();
    assertThat(jwt.isVerifyToken(jwt.createRefreshToken(1L))).isFalse();
    assertThat(jwt.isVerifyToken("not-a-jwt")).isFalse();
  }
}
