package com.easyrent.backend.domain.v1.gasbill.entity;

import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 한 번의 가스비 예측 이벤트. 사용자가 직전 3개월 청구액을 입력하면 다음 달 예측값을 함께 저장한다 (1 row = 입력 + 예측 세트). */
@Entity
@Table(
    name = "gas_bill_record",
    indexes = {@Index(name = "idx_gas_bill_user", columnList = "user_id")})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class GasBillRecord extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  /** 가장 오래된 입력 달 (예: 2026-03) */
  @Column(name = "input_month1", nullable = false, length = 7)
  private String inputMonth1;

  @Column(name = "amount1", nullable = false)
  private long amount1;

  @Column(name = "input_month2", nullable = false, length = 7)
  private String inputMonth2;

  @Column(name = "amount2", nullable = false)
  private long amount2;

  /** 가장 최근 입력 달 */
  @Column(name = "input_month3", nullable = false, length = 7)
  private String inputMonth3;

  @Column(name = "amount3", nullable = false)
  private long amount3;

  /** 예측 대상 월 (= input_month3 + 1개월) */
  @Column(name = "predicted_month", nullable = false, length = 7)
  private String predictedMonth;

  @Column(name = "predicted_amount", nullable = false)
  private long predictedAmount;

  @Column(name = "recorded_at", nullable = false)
  private LocalDateTime recordedAt;

  /** Gemini 가 생성한 절약 팁 2개를 줄바꿈(\n)으로 join 해 저장. 실패 시 null(프론트 폴백). */
  @Column(name = "ai_comment", length = 500)
  private String aiTips;

  @Builder
  public GasBillRecord(
      User user,
      String inputMonth1,
      long amount1,
      String inputMonth2,
      long amount2,
      String inputMonth3,
      long amount3,
      String predictedMonth,
      long predictedAmount,
      LocalDateTime recordedAt) {
    this.user = user;
    this.inputMonth1 = inputMonth1;
    this.amount1 = amount1;
    this.inputMonth2 = inputMonth2;
    this.amount2 = amount2;
    this.inputMonth3 = inputMonth3;
    this.amount3 = amount3;
    this.predictedMonth = predictedMonth;
    this.predictedAmount = predictedAmount;
    this.recordedAt = recordedAt;
  }

  /** 같은 날짜에 재저장 시 in-place 갱신 */
  public void update(
      String inputMonth1,
      long amount1,
      String inputMonth2,
      long amount2,
      String inputMonth3,
      long amount3,
      String predictedMonth,
      long predictedAmount,
      LocalDateTime recordedAt) {
    this.inputMonth1 = inputMonth1;
    this.amount1 = amount1;
    this.inputMonth2 = inputMonth2;
    this.amount2 = amount2;
    this.inputMonth3 = inputMonth3;
    this.amount3 = amount3;
    this.predictedMonth = predictedMonth;
    this.predictedAmount = predictedAmount;
    this.recordedAt = recordedAt;
  }

  /** Gemini 절약 팁 캐시 (저장/갱신 직후 1회 세팅, 줄바꿈 join 문자열). */
  public void applyAiTips(String aiTips) {
    this.aiTips = aiTips;
  }
}
