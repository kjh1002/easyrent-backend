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
public class AdminUserListResponse {

  private Long id;
  private String email;
  private String name;
  private String phone;
  private String provider;

  @JsonProperty("pointBalance")
  private Integer pointBalance;

  @JsonProperty("isActive")
  private Boolean isActive;

  @JsonProperty("deleted")
  private Boolean deleted;

  /** UserStatus enum 명: ACTIVE / SUSPENDED / WITHDRAWN. */
  @JsonProperty("status")
  private String status;

  @JsonProperty("contractsCount")
  private Integer contractsCount;

  @JsonProperty("paymentsCount")
  private Integer paymentsCount;

  @JsonProperty("totalPaymentAmount")
  private Long totalPaymentAmount;

  @JsonProperty("lastLoginAt")
  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime lastLoginAt;

  @JsonProperty("createdAt")
  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime createdAt;

  @Builder
  public AdminUserListResponse(
      Long id,
      String email,
      String name,
      String phone,
      String provider,
      Integer pointBalance,
      Boolean isActive,
      Boolean deleted,
      String status,
      Integer contractsCount,
      Integer paymentsCount,
      Long totalPaymentAmount,
      LocalDateTime lastLoginAt,
      LocalDateTime createdAt) {
    this.id = id;
    this.email = email;
    this.name = name;
    this.phone = phone;
    this.provider = provider;
    this.pointBalance = pointBalance;
    this.isActive = isActive;
    this.deleted = deleted;
    this.status = status;
    this.contractsCount = contractsCount;
    this.paymentsCount = paymentsCount;
    this.totalPaymentAmount = totalPaymentAmount;
    this.lastLoginAt = lastLoginAt;
    this.createdAt = createdAt;
  }
}
