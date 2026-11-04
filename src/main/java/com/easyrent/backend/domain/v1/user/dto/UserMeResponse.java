package com.easyrent.backend.domain.v1.user.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class UserMeResponse {

  private Long id;
  private String email;
  private String name;
  private String displayName; // 통장 표시 이름
  private String phone;
  private LocalDate birth;
  private String provider;
  private Integer pointBalance;
  private String referralCode;
  private NotificationSettingsDto notificationSettings;
  private Boolean signupCompleted;

  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime createdAt;

  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime lastLoginAt;

  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime updatedAt;

  @Builder
  public UserMeResponse(
      Long id,
      String email,
      String name,
      String displayName,
      String phone,
      LocalDate birth,
      String provider,
      Integer pointBalance,
      String referralCode,
      NotificationSettingsDto notificationSettings,
      LocalDateTime createdAt,
      LocalDateTime lastLoginAt,
      LocalDateTime updatedAt,
      Boolean signupCompleted) {
    this.id = id;
    this.email = email;
    this.name = name;
    this.displayName = displayName;
    this.phone = phone;
    this.birth = birth;
    this.provider = provider;
    this.pointBalance = pointBalance;
    this.referralCode = referralCode;
    this.notificationSettings = notificationSettings;
    this.createdAt = createdAt;
    this.lastLoginAt = lastLoginAt;
    this.updatedAt = updatedAt;
    this.signupCompleted = signupCompleted;
  }

  @Getter
  @Setter
  @NoArgsConstructor
  @AllArgsConstructor
  @Builder
  public static class NotificationSettingsDto {
    @com.fasterxml.jackson.annotation.JsonProperty("payment_3days")
    private Boolean payment_3days;

    @com.fasterxml.jackson.annotation.JsonProperty("payment_1day")
    private Boolean payment_1day;

    @com.fasterxml.jackson.annotation.JsonProperty("payment_complete")
    private Boolean payment_complete;

    @com.fasterxml.jackson.annotation.JsonProperty("payment_fail")
    private Boolean payment_fail;

    @com.fasterxml.jackson.annotation.JsonProperty("coupon_expire")
    private Boolean coupon_expire;

    @com.fasterxml.jackson.annotation.JsonProperty("event")
    private Boolean event;

    @com.fasterxml.jackson.annotation.JsonProperty("announcement")
    private Boolean announcement;

    @com.fasterxml.jackson.annotation.JsonProperty("marketing")
    private Boolean marketing;
  }
}
