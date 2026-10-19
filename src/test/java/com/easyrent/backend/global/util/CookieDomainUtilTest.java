package com.easyrent.backend.global.util;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** 인증 쿠키 도메인 규칙 — 이지렌트 계열만 공유 쿠키, 화이트라벨·비prod 는 host-only. */
@Tag("unit")
class CookieDomainUtilTest {

  @Test
  void domainForHost() {
    assertThat(CookieDomainUtil.domainForHost("easyrent.example.com", true))
        .isEqualTo(".easyrent.example.com");
    assertThat(CookieDomainUtil.domainForHost("www.easyrent.example.com", true))
        .isEqualTo(".easyrent.example.com");
    assertThat(CookieDomainUtil.domainForHost("partner.example.com", true)).isNull();
    assertThat(CookieDomainUtil.domainForHost("evil-easyrent.example.com", true)).isNull();
    assertThat(CookieDomainUtil.domainForHost(null, true)).isNull();
    assertThat(CookieDomainUtil.domainForHost("easyrent.example.com", false)).isNull();
  }
}
