package com.easyrent.backend.domain.v1.auth.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class AuthUserResponse {

  private Long id;
  private String email;
  private String name;
  private String phone;
  private String provider;
  private Integer pointBalance;
  private String referralCode;
  private Boolean signupCompleted;

  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime createdAt;

  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime lastLoginAt;

  @Builder
  public AuthUserResponse(
      Long id,
      String email,
      String name,
      String phone,
      String provider,
      Integer pointBalance,
      String referralCode,
      Boolean signupCompleted,
      LocalDateTime createdAt,
      LocalDateTime lastLoginAt) {
    this.id = id;
    this.email = email;
    this.name = name;
    this.phone = phone;
    this.provider = provider;
    this.pointBalance = pointBalance;
    this.referralCode = referralCode;
    this.signupCompleted = signupCompleted;
    this.createdAt = createdAt;
    this.lastLoginAt = lastLoginAt;
  }
}
