package com.easyrent.backend.domain.v1.payment.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class ReceiptResponse {

  private Long paymentId;

  @JsonProperty("receiptUrl")
  private String receiptUrl;

  @JsonProperty("generatedAt")
  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime generatedAt;

  @Builder
  public ReceiptResponse(Long paymentId, String receiptUrl, LocalDateTime generatedAt) {
    this.paymentId = paymentId;
    this.receiptUrl = receiptUrl;
    this.generatedAt = generatedAt;
  }
}
