package com.easyrent.backend.domain.v1.auth.client;

import com.easyrent.backend.domain.v1.auth.dto.oauth.SocialUserInfo;

/** OAuth 토큰 교환 및 사용자 정보 조회 인터페이스 */
public interface OAuthClient {

  /**
   * 인가 코드로 액세스 토큰 교환
   *
   * @param code 인가 코드
   * @param redirectUri 콜백 시 사용한 리다이렉트 URI (토큰 요청 시 동일해야 함)
   * @return 액세스 토큰
   */
  String exchangeToken(String code, String redirectUri);

  /**
   * 액세스 토큰으로 사용자 정보 조회
   *
   * @param accessToken 액세스 토큰
   * @return 소셜 사용자 정보
   */
  SocialUserInfo fetchUserInfo(String accessToken);
}
