package com.easyrent.backend.domain.v1.admin.service;

import com.easyrent.backend.domain.v1.admin.dto.DashboardStatsResponse;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentStatus;
import com.easyrent.backend.domain.v1.payment.repository.PaymentRepository;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AdminDashboardService {

  /** 활성 계약으로 집계되는 상태 집합 (DRAFT/REVIEW_PENDING/CANCELLED 제외). */
  private static final Set<ContractStatus> ACTIVE_STATUSES =
      Set.of(
          ContractStatus.REGISTERED,
          ContractStatus.SCHEDULED,
          ContractStatus.TRANSFERRING,
          ContractStatus.PAID);

  private final UserRepository userRepository;
  private final ContractRepository contractRepository;
  private final PaymentRepository paymentRepository;

  public DashboardStatsResponse getStats() {
    long totalUsers = userRepository.count();
    long activeUsers = userRepository.countByDeletedFalse();
    long deletedUsers = userRepository.countByDeletedTrue();
    long totalContracts = contractRepository.count();
    long activeContracts = contractRepository.countByStatusInAndDeletedFalse(ACTIVE_STATUSES);
    long totalPayments = paymentRepository.count();

    BigDecimal totalRevenue = paymentRepository.sumFinalAmountByStatus(PaymentStatus.COMPLETED);
    YearMonth currentMonth = YearMonth.now();
    BigDecimal monthlyRevenue =
        paymentRepository.sumFinalAmountByStatusAndMonth(
            PaymentStatus.COMPLETED, currentMonth.getYear(), currentMonth.getMonthValue());

    long newUsersThisMonth =
        userRepository.countByCreatedAtMonth(currentMonth.getYear(), currentMonth.getMonthValue());
    long newContractsThisMonth =
        contractRepository.countByCreatedAtMonth(
            currentMonth.getYear(), currentMonth.getMonthValue());
    long paymentsThisMonth =
        paymentRepository.countByStatusInAndMonth(
            List.of(PaymentStatus.COMPLETED, PaymentStatus.FAILED),
            currentMonth.getYear(),
            currentMonth.getMonthValue());

    long completedCount = paymentRepository.countByStatus(PaymentStatus.COMPLETED);
    long failedCount = paymentRepository.countByStatus(PaymentStatus.FAILED);
    double paymentSuccessRate =
        (completedCount + failedCount) > 0
            ? (double) completedCount / (completedCount + failedCount) * 100
            : 0;

    long averagePaymentAmount =
        completedCount > 0
            ? totalRevenue
                .divide(BigDecimal.valueOf(completedCount), 0, java.math.RoundingMode.DOWN)
                .longValue()
            : 0;

    List<DashboardStatsResponse.MonthStatDto> byMonth = new ArrayList<>();
    for (int i = 5; i >= 0; i--) {
      YearMonth month = currentMonth.minusMonths(i);
      BigDecimal revenue =
          paymentRepository.sumFinalAmountByStatusAndMonth(
              PaymentStatus.COMPLETED, month.getYear(), month.getMonthValue());
      long payments =
          paymentRepository.countByStatusInAndMonth(
              List.of(PaymentStatus.COMPLETED), month.getYear(), month.getMonthValue());
      long newUsers = userRepository.countByCreatedAtMonth(month.getYear(), month.getMonthValue());
      byMonth.add(
          DashboardStatsResponse.MonthStatDto.builder()
              .month(month.toString())
              .revenue(revenue.longValue())
              .payments(payments)
              .newUsers(newUsers)
              .build());
    }

    Map<String, Long> byPaymentStatus = new HashMap<>();
    byPaymentStatus.put("COMPLETED", paymentRepository.countByStatus(PaymentStatus.COMPLETED));
    byPaymentStatus.put("FAILED", paymentRepository.countByStatus(PaymentStatus.FAILED));
    byPaymentStatus.put("CANCELED", paymentRepository.countByStatus(PaymentStatus.CANCELED));

    // ContractStatus 7개 분포
    Map<String, Long> byContractStatus = new HashMap<>();
    for (ContractStatus cs : ContractStatus.values()) {
      byContractStatus.put(cs.name(), contractRepository.countByStatusAndDeletedFalse(cs));
    }

    DashboardStatsResponse.StatisticsDto statistics =
        DashboardStatsResponse.StatisticsDto.builder()
            .byMonth(byMonth)
            .byPaymentStatus(byPaymentStatus)
            .byContractStatus(byContractStatus)
            .build();

    return DashboardStatsResponse.builder()
        .totalUsers(totalUsers)
        .activeUsers(activeUsers)
        .deletedUsers(deletedUsers)
        .totalContracts(totalContracts)
        .activeContracts(activeContracts)
        .totalPayments(totalPayments)
        .totalRevenue(totalRevenue.longValue())
        .monthlyRevenue(monthlyRevenue.longValue())
        .newUsersThisMonth(newUsersThisMonth)
        .newContractsThisMonth(newContractsThisMonth)
        .paymentsThisMonth(paymentsThisMonth)
        .paymentSuccessRate(paymentSuccessRate)
        .averagePaymentAmount(averagePaymentAmount)
        .statistics(statistics)
        .build();
  }
}
