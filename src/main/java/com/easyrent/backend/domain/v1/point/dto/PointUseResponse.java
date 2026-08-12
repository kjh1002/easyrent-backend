package com.easyrent.backend.domain.v1.point.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class PointUseResponse {

  private String message;

  @JsonProperty("usedAmount")
  private Integer usedAmount;

  @JsonProperty("newBalance")
  private Integer newBalance;

  @JsonProperty("pointId")
  private Long pointId;

  @Builder
  public PointUseResponse(String message, Integer usedAmount, Integer newBalance, Long pointId) {
    this.message = message;
    this.usedAmount = usedAmount;
    this.newBalance = newBalance;
    this.pointId = pointId;
  }
}
