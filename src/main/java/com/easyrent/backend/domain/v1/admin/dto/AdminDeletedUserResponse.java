package com.easyrent.backend.domain.v1.admin.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class AdminDeletedUserResponse {

  private Long id;
  private String email;
  private String name;
  private String phone;
  private String provider;

  @JsonProperty("deleted")
  private Boolean deleted;

  @JsonProperty("deletedAt")
  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime deletedAt;

  @JsonProperty("withdrawalReason")
  private String withdrawalReason;

  @JsonProperty("recoverableUntil")
  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime recoverableUntil;

  @Builder
  public AdminDeletedUserResponse(
      Long id,
      String email,
      String name,
      String phone,
      String provider,
      Boolean deleted,
      LocalDateTime deletedAt,
      String withdrawalReason,
      LocalDateTime recoverableUntil) {
    this.id = id;
    this.email = email;
    this.name = name;
    this.phone = phone;
    this.provider = provider;
    this.deleted = deleted;
    this.deletedAt = deletedAt;
    this.withdrawalReason = withdrawalReason;
    this.recoverableUntil = recoverableUntil;
  }
}
