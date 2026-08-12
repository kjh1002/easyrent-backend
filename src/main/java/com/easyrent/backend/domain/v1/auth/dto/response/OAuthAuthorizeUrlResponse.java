package com.easyrent.backend.domain.v1.auth.dto.response;

import lombok.Builder;
import lombok.Getter;

/** OAuth 인증 URL 응답 - 프론트에서 해당 URL로 리다이렉트 */
@Getter
@Builder
public class OAuthAuthorizeUrlResponse {

  private final String authorizeUrl;
}
