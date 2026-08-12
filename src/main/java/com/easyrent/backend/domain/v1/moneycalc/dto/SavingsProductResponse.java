package com.easyrent.backend.domain.v1.moneycalc.dto;

import java.util.List;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 금감원 적금 상품 1건 + 만기 옵션 묶음 */
@Getter
@Setter
@NoArgsConstructor
public class SavingsProductResponse {

  /** "{회사코드}-{상품코드}" 형태 (프론트 key 용) */
  private String id;

  private String bank;
  private String name;

  /** 표시 기준 기본 금리 (선택 만기의 intr_rate) */
  private double baseRate;

  /** 표시 기준 우대 금리 (선택 만기의 intr_rate2 — null 인 경우 baseRate와 동일) */
  private double maxRate;

  /** 선택된 만기(개월) */
  private int term;

  /** 태그 (적립방식/단리복리/우대조건 유무 등 사용자에게 보여줄 짧은 라벨) */
  private List<String> tags;

  @Builder
  public SavingsProductResponse(
      String id,
      String bank,
      String name,
      double baseRate,
      double maxRate,
      int term,
      List<String> tags) {
    this.id = id;
    this.bank = bank;
    this.name = name;
    this.baseRate = baseRate;
    this.maxRate = maxRate;
    this.term = term;
    this.tags = tags;
  }
}
