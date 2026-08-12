package com.easyrent.backend.domain.v1.moneycalc.entity;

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
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 사용자의 월 단위 돈 계산 기록. (user_id, year_month)가 unique → upsert 동작. */
@Entity
@Table(
    name = "money_calc_record",
    uniqueConstraints =
        @UniqueConstraint(
            name = "uq_money_calc_user_month",
            columnNames = {"user_id", "record_month"}),
    indexes = {@Index(name = "idx_money_calc_user", columnList = "user_id")})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MoneyCalcRecord extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  /**
   * "YYYY-MM" 형식. 같은 월의 재계산은 upsert (덮어쓰기). 컬럼명을 record_month로 둔 이유: year_month는 MariaDB 예약어라
   * CREATE TABLE/INSERT 시 문법 충돌.
   */
  @Column(name = "record_month", nullable = false, length = 7)
  private String yearMonth;

  /** 기록 일자(마지막 저장 시각의 날짜). 응답에서 'YYYY년 M월 D일' 표시용 */
  @Column(name = "recorded_at", nullable = false)
  private LocalDate recordedAt;

  @Column(name = "salary", nullable = false)
  private long salary;

  @Column(name = "rent", nullable = false)
  private long rent;

  @Column(name = "maintenance", nullable = false)
  private long maintenance;

  @Column(name = "transport", nullable = false)
  private long transport;

  @Column(name = "food", nullable = false)
  private long food;

  @Column(name = "insurance", nullable = false)
  private long insurance;

  @Column(name = "communication", nullable = false)
  private long communication;

  @Column(name = "subscription", nullable = false)
  private long subscription;

  @Column(name = "savings", nullable = false)
  private long savings;

  /** Gemini가 생성한 자금 흐름 라벨 ("안정적"/"보통"/"주의"). null이면 rule-based 폴백 사용. */
  @Column(name = "ai_fixed_status", length = 20)
  private String aiFixedStatus;

  /** Gemini가 생성한 배너 한 줄 문구 (예: "안정적 자금 흐름이에요"). null이면 rule-based 폴백 사용. */
  @Column(name = "ai_fixed_status_headline", length = 60)
  private String aiFixedStatusHeadline;

  /** Gemini가 생성한 인사이트 코멘트. null이면 rule-based 폴백 사용. */
  @Column(name = "ai_comment", length = 500)
  private String aiComment;

  @Builder
  public MoneyCalcRecord(
      User user,
      String yearMonth,
      LocalDate recordedAt,
      long salary,
      long rent,
      long maintenance,
      long transport,
      long food,
      long insurance,
      long communication,
      long subscription,
      long savings) {
    this.user = user;
    this.yearMonth = yearMonth;
    this.recordedAt = recordedAt;
    this.salary = salary;
    this.rent = rent;
    this.maintenance = maintenance;
    this.transport = transport;
    this.food = food;
    this.insurance = insurance;
    this.communication = communication;
    this.subscription = subscription;
    this.savings = savings;
  }

  /** 같은 월 upsert 시 호출. 입력값이 바뀌었으므로 AI 캐시는 무효화. */
  public void update(
      LocalDate recordedAt,
      long salary,
      long rent,
      long maintenance,
      long transport,
      long food,
      long insurance,
      long communication,
      long subscription,
      long savings) {
    this.recordedAt = recordedAt;
    this.salary = salary;
    this.rent = rent;
    this.maintenance = maintenance;
    this.transport = transport;
    this.food = food;
    this.insurance = insurance;
    this.communication = communication;
    this.subscription = subscription;
    this.savings = savings;
    this.aiFixedStatus = null;
    this.aiFixedStatusHeadline = null;
    this.aiComment = null;
  }

  public void setAiInsight(String fixedStatus, String fixedStatusHeadline, String comment) {
    this.aiFixedStatus = fixedStatus;
    this.aiFixedStatusHeadline = fixedStatusHeadline;
    this.aiComment = comment;
  }
}
