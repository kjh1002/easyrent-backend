package com.easyrent.backend.domain.v1.point.dto;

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
public class PointListResponse {

  private Long id;
  private Integer amount;
  private Integer balance;

  @JsonProperty("point_type")
  private String pointType;

  private String description;

  @JsonProperty("related_payment_id")
  private Long relatedPaymentId;

  @JsonProperty("expired_at")
  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime expiredAt;

  @JsonProperty("created_at")
  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime createdAt;

  @Builder
  public PointListResponse(
      Long id,
      Integer amount,
      Integer balance,
      String pointType,
      String description,
      Long relatedPaymentId,
      LocalDateTime expiredAt,
      LocalDateTime createdAt) {
    this.id = id;
    this.amount = amount;
    this.balance = balance;
    this.pointType = pointType;
    this.description = description;
    this.relatedPaymentId = relatedPaymentId;
    this.expiredAt = expiredAt;
    this.createdAt = createdAt;
  }
}
