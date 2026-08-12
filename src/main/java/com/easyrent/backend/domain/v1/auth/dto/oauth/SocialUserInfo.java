package com.easyrent.backend.domain.v1.auth.dto.oauth;

import java.time.LocalDate;
import lombok.Builder;
import lombok.Getter;

/** OAuth(카카오/네이버)에서 조회한 사용자 정보 */
@Getter
@Builder
public class SocialUserInfo {

  private final String provider;
  private final String providerId;
  private final String email;
  private final String name;
  private final String phone;
  private final LocalDate birthDate;
}
