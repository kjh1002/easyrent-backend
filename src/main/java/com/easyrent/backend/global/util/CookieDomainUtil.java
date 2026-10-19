package com.easyrent.backend.global.util;

/**
 * 인증 쿠키(access/refresh)의 도메인을 요청 호스트 기준으로 결정한다.
 *
 * <p>이지렌트 계열({@code easyrent.example.com} / {@code *.easyrent.example.com})은 {@code
 * .easyrent.example.com} 공유 쿠키(www 등 서브도메인 간 공유), 그 외(화이트라벨 도메인)는 host-only(null)로 해당 도메인에만 쿠키가 박히게
 * 한다. 비prod(로컬)는 도메인 없음.
 *
 * <p>모든 쿠키 발급 지점(OAuth 콜백, refresh)이 이 규칙을 공유해, 화이트라벨 도메인에 공유 쿠키가 잘못 박혀 세션이 유출/거부되는 일을 막는다.
 */
public final class CookieDomainUtil {

  private CookieDomainUtil() {}

  /** 이지렌트 계열은 {@code .easyrent.example.com}, 그 외(화이트라벨)는 host-only(null). 비prod 는 도메인 없음. */
  public static String domainForHost(String host, boolean isProd) {
    if (!isProd) {
      return null;
    }
    if (host != null
        && (host.equals("easyrent.example.com") || host.endsWith(".easyrent.example.com"))) {
      return ".easyrent.example.com";
    }
    return null; // host-only — 화이트라벨 도메인에만 쿠키 박힘
  }
}
