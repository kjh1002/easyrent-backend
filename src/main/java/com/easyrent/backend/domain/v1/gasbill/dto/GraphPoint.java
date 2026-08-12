package com.easyrent.backend.domain.v1.gasbill.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class GraphPoint {

  private String label; // "2026.03"
  private long value;
  private boolean predicted;

  @Builder
  public GraphPoint(String label, long value, boolean predicted) {
    this.label = label;
    this.value = value;
    this.predicted = predicted;
  }
}
