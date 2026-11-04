package com.easyrent.backend.domain.v1.contract.dto.response;

import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class ContractCancelResponse {

  private String message;
  private Long contractId;
  private ContractStatus status;

  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime cancelledAt;

  @Builder
  public ContractCancelResponse(
      String message, Long contractId, ContractStatus status, LocalDateTime cancelledAt) {
    this.message = message;
    this.contractId = contractId;
    this.status = status;
    this.cancelledAt = cancelledAt;
  }
}
