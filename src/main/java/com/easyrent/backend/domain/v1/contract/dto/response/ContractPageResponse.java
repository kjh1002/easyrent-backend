package com.easyrent.backend.domain.v1.contract.dto.response;

import java.util.List;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class ContractPageResponse {

  /** 수수료율 (고정 1.95%) */
  private double feeRate = 1.95;

  private List<ContractListResponse> contracts;
  private int totalPages;
  private long totalElements;
  private int currentPage;

  @Builder
  public ContractPageResponse(
      Double feeRate,
      List<ContractListResponse> contracts,
      int totalPages,
      long totalElements,
      int currentPage) {
    this.feeRate = feeRate != null ? feeRate : 1.95;
    this.contracts = contracts;
    this.totalPages = totalPages;
    this.totalElements = totalElements;
    this.currentPage = currentPage;
  }
}
