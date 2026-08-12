package com.easyrent.backend.domain.v1.moneycalc.dto;

import java.time.LocalDate;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 월별 기록 목록 카드용 요약 */
@Getter
@Setter
@NoArgsConstructor
public class MoneyCalcRecordSummaryResponse {

  private Long id;
  private String yearMonth;
  private LocalDate recordedAt;
  private long income; // = salary
  private long fixedAmount;
  private int fixedRatio;
  private long available;

  @Builder
  public MoneyCalcRecordSummaryResponse(
      Long id,
      String yearMonth,
      LocalDate recordedAt,
      long income,
      long fixedAmount,
      int fixedRatio,
      long available) {
    this.id = id;
    this.yearMonth = yearMonth;
    this.recordedAt = recordedAt;
    this.income = income;
    this.fixedAmount = fixedAmount;
    this.fixedRatio = fixedRatio;
    this.available = available;
  }
}
