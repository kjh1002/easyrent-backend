package com.easyrent.backend.domain.v1.payment.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class PaymentListResponse {

  private Long id;

  @JsonProperty("order_id")
  private String orderId;

  @JsonProperty("order_name")
  private String orderName;

  private Long contractId;

  @JsonProperty("property_address")
  private String propertyAddress;

  @JsonProperty("property_address_detail")
  private String propertyAddressDetail;

  @JsonProperty("property_address_alias")
  private String propertyAddressAlias;

  @JsonProperty("final_amount")
  private BigDecimal finalAmount;

  private String method;

  @JsonProperty("card_company")
  private String cardCompany;

  @JsonProperty("card_number")
  private String cardNumber;

  private String status;

  @JsonProperty("approved_at")
  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime approvedAt;

  @JsonProperty("transferred_at")
  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime transferredAt;

  @JsonProperty("cancelled_at")
  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime cancelledAt;

  private boolean transferFailed;

  /** 취소 요청이 접수되어 PG 처리를 기다리는 중. */
  private boolean cancelRequested;

  @JsonProperty("createdAt")
  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime createdAt;

  @JsonProperty("payment_day")
  private Integer paymentDay;

  @JsonProperty("payment_type")
  private String paymentType;

  @JsonProperty("next_payment_date")
  private LocalDate nextPaymentDate;

  @Builder
  public PaymentListResponse(
      Long id,
      String orderId,
      String orderName,
      Long contractId,
      String propertyAddress,
      String propertyAddressDetail,
      String propertyAddressAlias,
      BigDecimal finalAmount,
      String method,
      String cardCompany,
      String cardNumber,
      String status,
      LocalDateTime approvedAt,
      LocalDateTime transferredAt,
      LocalDateTime cancelledAt,
      LocalDateTime createdAt,
      Integer paymentDay,
      String paymentType,
      LocalDate nextPaymentDate) {
    this.id = id;
    this.orderId = orderId;
    this.orderName = orderName;
    this.contractId = contractId;
    this.propertyAddress = propertyAddress;
    this.propertyAddressDetail = propertyAddressDetail;
    this.propertyAddressAlias = propertyAddressAlias;
    this.finalAmount = finalAmount;
    this.method = method;
    this.cardCompany = cardCompany;
    this.cardNumber = cardNumber;
    this.status = status;
    this.approvedAt = approvedAt;
    this.transferredAt = transferredAt;
    this.cancelledAt = cancelledAt;
    this.createdAt = createdAt;
    this.paymentDay = paymentDay;
    this.paymentType = paymentType;
    this.nextPaymentDate = nextPaymentDate;
  }
}
