package com.easyrent.backend.domain.v1.moneycalc.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 월세/관리비 불러오기 후보 (사용자의 기존 계약에서 추출) */
@Getter
@Setter
@NoArgsConstructor
public class MoneyCalcLoadCandidateResponse {

  private Long contractId;

  /** "house"(주거) | "building"(법인/상가) — 프론트 아이콘 매핑용 */
  private String type;

  /** 별칭이 있으면 별칭, 없으면 주소 */
  private String label;

  private long amount;

  @Builder
  public MoneyCalcLoadCandidateResponse(Long contractId, String type, String label, long amount) {
    this.contractId = contractId;
    this.type = type;
    this.label = label;
    this.amount = amount;
  }
}
