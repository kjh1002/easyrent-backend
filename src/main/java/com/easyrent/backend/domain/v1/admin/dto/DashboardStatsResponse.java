package com.easyrent.backend.domain.v1.admin.dto;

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
public class DashboardStatsResponse {

  private long totalUsers;
  private long activeUsers;
  private long deletedUsers;
  private long totalContracts;
  private long activeContracts;
  private long totalPayments;
  private long totalRevenue;
  private long monthlyRevenue;
  private long newUsersThisMonth;
  private long newContractsThisMonth;
  private long paymentsThisMonth;
  private double paymentSuccessRate;
  private long averagePaymentAmount;
  private StatisticsDto statistics;

  @Getter
  @Setter
  @NoArgsConstructor
  @AllArgsConstructor
  @Builder
  public static class StatisticsDto {
    private List<MonthStatDto> byMonth;
    private Map<String, Long> byPaymentStatus;

    /** ContractStatus 7개 별 카운트 — 관리자 대시보드 상태 분포. */
    private Map<String, Long> byContractStatus;
  }

  @Getter
  @Setter
  @NoArgsConstructor
  @AllArgsConstructor
  @Builder
  public static class MonthStatDto {
    private String month;
    private long revenue;
    private long payments;
    private long newUsers;
  }

  @Builder
  public DashboardStatsResponse(
      long totalUsers,
      long activeUsers,
      long deletedUsers,
      long totalContracts,
      long activeContracts,
      long totalPayments,
      long totalRevenue,
      long monthlyRevenue,
      long newUsersThisMonth,
      long newContractsThisMonth,
      long paymentsThisMonth,
      double paymentSuccessRate,
      long averagePaymentAmount,
      StatisticsDto statistics) {
    this.totalUsers = totalUsers;
    this.activeUsers = activeUsers;
    this.deletedUsers = deletedUsers;
    this.totalContracts = totalContracts;
    this.activeContracts = activeContracts;
    this.totalPayments = totalPayments;
    this.totalRevenue = totalRevenue;
    this.monthlyRevenue = monthlyRevenue;
    this.newUsersThisMonth = newUsersThisMonth;
    this.newContractsThisMonth = newContractsThisMonth;
    this.paymentsThisMonth = paymentsThisMonth;
    this.paymentSuccessRate = paymentSuccessRate;
    this.averagePaymentAmount = averagePaymentAmount;
    this.statistics = statistics;
  }
}
