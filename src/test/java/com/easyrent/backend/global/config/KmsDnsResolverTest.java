package com.easyrent.backend.global.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class KmsDnsResolverTest {

  private static final InetAddress[] SYSTEM = {InetAddress.getLoopbackAddress()};

  @Test
  @DisplayName("시스템 DNS 가 답하면 권한 네임서버에는 묻지 않는다")
  void usesSystemDnsWhenItAnswers() throws Exception {
    AtomicInteger fallbackCalls = new AtomicInteger();
    KmsDnsResolver resolver =
        new KmsDnsResolver(
            host -> SYSTEM,
            host -> {
              fallbackCalls.incrementAndGet();
              return SYSTEM;
            });

    assertThat(resolver.resolve("vault.example")).isSameAs(SYSTEM);
    assertThat(fallbackCalls.get()).isZero();
  }

  @Test
  @DisplayName("시스템 DNS 가 이름을 못 찾으면 권한 네임서버의 답을 쓰고, 거기서도 없으면 실패한다")
  void fallsBackToAuthoritativeServers() throws Exception {
    InetAddress[] authoritative = {
      InetAddress.getByAddress("vault.example", new byte[] {10, 0, 0, 7})
    };
    KmsDnsResolver resolver =
        new KmsDnsResolver(
            host -> {
              throw new UnknownHostException(host);
            },
            host -> authoritative);

    assertThat(resolver.resolve("vault.example")).isSameAs(authoritative);

    KmsDnsResolver unresolved =
        new KmsDnsResolver(
            host -> {
              throw new UnknownHostException(host);
            },
            host -> {
              throw new UnknownHostException(host);
            });
    assertThatThrownBy(() -> unresolved.resolve("vault.example"))
        .isInstanceOf(UnknownHostException.class);
  }
}
