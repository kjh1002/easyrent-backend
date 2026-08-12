package com.easyrent.backend.domain.v1.point.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class PointUseRequest {

  @NotNull(message = "포인트 금액은 필수입니다.")
  @Min(value = 100, message = "포인트는 100원 이상이어야 합니다.")
  private Integer amount;

  @NotNull(message = "결제 ID는 필수입니다.")
  private Long paymentId;

  @Builder
  public PointUseRequest(Integer amount, Long paymentId) {
    this.amount = amount;
    this.paymentId = paymentId;
  }
}
