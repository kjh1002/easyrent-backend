package com.easyrent.backend.domain.v1.lottorent.dto;

import java.time.LocalDate;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 날짜별 회차 생성 횟수 요약 (이전 추천 기록 목록용) */
@Getter
@Setter
@NoArgsConstructor
public class LottoDateSummaryResponse {

  private LocalDate date;
  private long count;

  @Builder
  public LottoDateSummaryResponse(LocalDate date, long count) {
    this.date = date;
    this.count = count;
  }
}
