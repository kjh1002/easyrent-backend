package com.easyrent.backend.domain.v1.user.dto;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class UserInfoResponse {
  private Integer id;
  private String name;
  private String email;
  private String birthDate;
  private Boolean termsAgreed;
  private String provider;
  private String planCode;
}
