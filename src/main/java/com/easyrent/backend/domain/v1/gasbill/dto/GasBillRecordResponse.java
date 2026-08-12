package com.easyrent.backend.domain.v1.gasbill.dto;

import java.time.LocalDateTime;
import java.util.List;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 한 가스비 예측 record. 입력값 echo + 예측 + 그래프(4포인트) + diff 메트릭. */
@Getter
@Setter
@NoArgsConstructor
public class GasBillRecordResponse {

  private Long id;
  private LocalDateTime recordedAt;

  private String month1;
  private long amount1;
  private String month2;
  private long amount2;
  private String month3;
  private long amount3;

  private String predictedMonth;
  private long predictedAmount;

  /** predictedAmount - amount3 (음수면 감소 추세) */
  private long diffFromLast;

  /** Gemini 가 생성한 가스비 절약 팁 2개. AI 실패 시 null (프론트 기본 팁 폴백). */
  private List<String> tips;

  /** 4 포인트: month1, month2, month3, predicted */
  private List<GraphPoint> graph;

  @Builder
  public GasBillRecordResponse(
      Long id,
      LocalDateTime recordedAt,
      String month1,
      long amount1,
      String month2,
      long amount2,
      String month3,
      long amount3,
      String predictedMonth,
      long predictedAmount,
      long diffFromLast,
      List<String> tips,
      List<GraphPoint> graph) {
    this.id = id;
    this.recordedAt = recordedAt;
    this.month1 = month1;
    this.amount1 = amount1;
    this.month2 = month2;
    this.amount2 = amount2;
    this.month3 = month3;
    this.amount3 = amount3;
    this.predictedMonth = predictedMonth;
    this.predictedAmount = predictedAmount;
    this.diffFromLast = diffFromLast;
    this.tips = tips;
    this.graph = graph;
  }
}
