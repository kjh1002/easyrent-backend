package com.easyrent.backend.domain.v1.admin.dto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class AdminUserDetailResponse {

  private UserDto user;
  private List<ContractSummaryDto> contracts;
  private List<PaymentSummaryDto> payments;
  private List<PointSummaryDto> points;
  private SummaryDto summary;

  @Getter
  @Setter
  @NoArgsConstructor
  @AllArgsConstructor
  @Builder
  public static class UserDto {
    private Long id;
    private String email;
    private String name;
    private String phone;
    private LocalDate birth;
    private String provider;
    private String providerId;
    private Integer pointBalance;
    private String referralCode;
    private Long referredBy;
    private Integer referredCount;
    private Boolean isActive;
    private Boolean deleted;

    /** UserStatus enum 명: ACTIVE / SUSPENDED / WITHDRAWN. */
    private String status;

    private String deviceToken;
    private Map<String, Boolean> notificationSettings;
    private LocalDateTime createdAt;
    private LocalDateTime lastLoginAt;
  }

  @Getter
  @Setter
  @NoArgsConstructor
  @AllArgsConstructor
  @Builder
  public static class ContractSummaryDto {
    private Long id;
    private String propertyAddress;
    private Long rentAmount;
    private Long managementFee;
    private String status;
    private String paymentType;
    private Integer paymentDay;
    private LocalDate nextPaymentDate;
    private LocalDateTime createdAt;
  }

  @Getter
  @Setter
  @NoArgsConstructor
  @AllArgsConstructor
  @Builder
  public static class PaymentSummaryDto {
    private Long id;
    private String orderId;
    private String orderName;
    private Long finalAmount;
    private String status;
    private String method;
    private LocalDateTime approvedAt;
  }

  @Getter
  @Setter
  @NoArgsConstructor
  @AllArgsConstructor
  @Builder
  public static class PointSummaryDto {
    private Long id;
    private Integer amount;
    private String pointType;
    private String description;
    private LocalDateTime createdAt;
  }

  @Getter
  @Setter
  @NoArgsConstructor
  @AllArgsConstructor
  @Builder
  public static class SummaryDto {
    private Integer totalContracts;
    private Integer activeContracts;
    private Integer totalPayments;
    private Long totalPaymentAmount;
    private Integer earnedPoints;
    private Integer usedPoints;
  }

  @Builder
  public AdminUserDetailResponse(
      UserDto user,
      List<ContractSummaryDto> contracts,
      List<PaymentSummaryDto> payments,
      List<PointSummaryDto> points,
      SummaryDto summary) {
    this.user = user;
    this.contracts = contracts;
    this.payments = payments;
    this.points = points;
    this.summary = summary;
  }
}
