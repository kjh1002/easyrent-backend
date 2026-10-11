package com.easyrent.backend.domain.v1.admin.controller;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

/** 감사 로그 IP 는 사용자가 위조한 X-Forwarded-For 첫 값이 아니라 LB 가 넣은 값을 쓴다. */
@Tag("unit")
class ClientIpResolveTest {

  @Test
  void prefersRealIpSetByLoadBalancer() {
    var req = new MockHttpServletRequest();
    req.addHeader("X-Forwarded-For", "6.6.6.6, 203.0.113.7");
    req.addHeader("X-Real-IP", "203.0.113.7");
    assertThat(AdminAuditController.resolveClientIp(req)).isEqualTo("203.0.113.7");
  }

  @Test
  void withoutRealIpUsesLastForwardedHop() {
    var req = new MockHttpServletRequest();
    req.addHeader("X-Forwarded-For", "6.6.6.6, 203.0.113.7");
    assertThat(AdminAuditController.resolveClientIp(req)).isEqualTo("203.0.113.7");
  }
}
