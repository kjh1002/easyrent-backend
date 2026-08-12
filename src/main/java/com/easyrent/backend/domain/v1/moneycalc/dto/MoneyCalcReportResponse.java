package com.easyrent.backend.domain.v1.moneycalc.dto;

import java.time.LocalDate;
import java.util.List;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 저장/조회 응답: 입력값 echo + 룰 기반 리포트 */
@Getter
@Setter
@NoArgsConstructor
public class MoneyCalcReportResponse {

  // 식별/메타
  private Long id;
  private String yearMonth;
  private LocalDate recordedAt;
  private String monthLabel; // "3월"

  // 입력 echo
  private long salary;
  private long rent;
  private long maintenance;
  private long transport;
  private long food;
  private long insurance;
  private long communication;
  private long subscription;
  private long savings;

  // 리포트
  private long fixedAmount;
  private int fixedRatio; // %
  private String fixedStatus; // "안정적" | "보통" | "주의"
  private String fixedStatusHeadline; // 배너 한 줄 문구 (예: "안정적 자금 흐름이에요")
  private long remaining; // available
  private long topExpenseAmount;
  private String topExpenseCategory; // 한글 라벨
  private long yearlySavings;
  private long dailyBudget;
  private List<BreakdownItem> breakdown;
  private String comment; // 룰 기반 한 줄 코멘트

  @Builder
  public MoneyCalcReportResponse(
      Long id,
      String yearMonth,
      LocalDate recordedAt,
      String monthLabel,
      long salary,
      long rent,
      long maintenance,
      long transport,
      long food,
      long insurance,
      long communication,
      long subscription,
      long savings,
      long fixedAmount,
      int fixedRatio,
      String fixedStatus,
      String fixedStatusHeadline,
      long remaining,
      long topExpenseAmount,
      String topExpenseCategory,
      long yearlySavings,
      long dailyBudget,
      List<BreakdownItem> breakdown,
      String comment) {
    this.id = id;
    this.yearMonth = yearMonth;
    this.recordedAt = recordedAt;
    this.monthLabel = monthLabel;
    this.salary = salary;
    this.rent = rent;
    this.maintenance = maintenance;
    this.transport = transport;
    this.food = food;
    this.insurance = insurance;
    this.communication = communication;
    this.subscription = subscription;
    this.savings = savings;
    this.fixedAmount = fixedAmount;
    this.fixedRatio = fixedRatio;
    this.fixedStatus = fixedStatus;
    this.fixedStatusHeadline = fixedStatusHeadline;
    this.remaining = remaining;
    this.topExpenseAmount = topExpenseAmount;
    this.topExpenseCategory = topExpenseCategory;
    this.yearlySavings = yearlySavings;
    this.dailyBudget = dailyBudget;
    this.breakdown = breakdown;
    this.comment = comment;
  }
}
