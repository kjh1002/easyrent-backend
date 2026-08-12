package com.easyrent.backend.domain.v1.payment.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class PaymentPrepareRequest {

  @NotNull(message = "계약 ID는 필수입니다.")
  private Long contractId;

  private Long couponId;
  private Integer usePoint;

  @Builder
  public PaymentPrepareRequest(Long contractId, Long couponId, Integer usePoint) {
    this.contractId = contractId;
    this.couponId = couponId;
    this.usePoint = usePoint;
  }
}
