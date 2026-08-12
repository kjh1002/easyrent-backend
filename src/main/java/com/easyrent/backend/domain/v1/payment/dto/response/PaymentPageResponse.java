package com.easyrent.backend.domain.v1.payment.dto.response;

import java.util.List;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class PaymentPageResponse {

  private List<PaymentListResponse> payments;
  private int totalPages;
  private long totalElements;
  private int currentPage;

  @Builder
  public PaymentPageResponse(
      List<PaymentListResponse> payments, int totalPages, long totalElements, int currentPage) {
    this.payments = payments;
    this.totalPages = totalPages;
    this.totalElements = totalElements;
    this.currentPage = currentPage;
  }
}
