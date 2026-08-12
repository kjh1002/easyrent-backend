package com.easyrent.backend.domain.v1.moneycalc.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class BreakdownItem {

  private String key; // rent, maintenance, ...
  private String label; // 월세, 관리비 ...
  private long amount;
  private int percent;
  private String tone; // 강조용 (예: "primary" | "danger" | "default")

  @Builder
  public BreakdownItem(String key, String label, long amount, int percent, String tone) {
    this.key = key;
    this.label = label;
    this.amount = amount;
    this.percent = percent;
    this.tone = tone;
  }
}
