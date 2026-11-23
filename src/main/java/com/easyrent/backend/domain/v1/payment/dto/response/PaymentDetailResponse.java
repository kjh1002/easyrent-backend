package com.easyrent.backend.domain.v1.payment.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class PaymentDetailResponse {

  private Long id;

  @JsonProperty("user_id")
  private Long userId;

  @JsonProperty("contract_id")
  private Long contractId;

  @JsonProperty("order_id")
  private String orderId;

  @JsonProperty("order_name")
  private String orderName;

  @JsonProperty("pg_transaction_id")
  private String pgTransactionId;

  private String method;

  @JsonProperty("card_number")
  private String cardNumber;

  @JsonProperty("card_company")
  private String cardCompany;

  @JsonProperty("installment_months")
  private Integer installmentMonths;

  @JsonProperty("base_amount")
  private BigDecimal baseAmount;

  @JsonProperty("coupon_discount")
  private BigDecimal couponDiscount;

  /** 적용한 쿠폰 이름 — FEE_DISCOUNT 쿠폰은 수수료율에 반영돼 coupon_discount 가 0 이므로 이름으로 사용 내역을 보여준다. */
  @JsonProperty("coupon_name")
  private String couponName;

  @JsonProperty("point_discount")
  private BigDecimal pointDiscount;

  private BigDecimal fee;

  @JsonProperty("pre_settlement_fee")
  private BigDecimal preSettlementFee;

  /** 수수료 부가세 (기본+선정산 수수료의 10%, 포인트 차감 전). */
  private BigDecimal vat;

  /**
   * 사용자가 지금 취소할 수 있는지 — 선정산 불가, 일반정산은 납부일 전날 23:00까지, 송금 실패 건은 항상 가능
   * (PaymentService.isUserCancelable).
   */
  private boolean cancelable;

  @JsonProperty("final_amount")
  private BigDecimal finalAmount;

  private String status;

  @JsonProperty("receipt_url")
  private String receiptUrl;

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

  /** 취소 요청이 접수되어 PG 처리를 기다리는 중 (영업일 3~5일 소요 가능). */
  private boolean cancelRequested;

  @JsonProperty("createdAt")
  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime createdAt;

  @JsonProperty("rent_amount")
  private BigDecimal rentAmount;

  @JsonProperty("management_fee")
  private BigDecimal managementFee;

  @JsonProperty("fee_rate")
  private BigDecimal feeRate;

  @JsonProperty("tenant_name")
  private String tenantName;

  @JsonProperty("recipient_name")
  private String recipientName;

  @JsonProperty("bank_name")
  private String bankName;

  @JsonProperty("account_number")
  private String accountNumber;

  @JsonProperty("property_address")
  private String propertyAddress;

  @JsonProperty("property_address_detail")
  private String propertyAddressDetail;

  @JsonProperty("payment_day")
  private Integer paymentDay;

  @JsonProperty("next_payment_date")
  private java.time.LocalDate nextPaymentDate;

  @JsonProperty("payment_type")
  private String paymentType;

  @Builder
  public PaymentDetailResponse(
      Long id,
      Long userId,
      Long contractId,
      String orderId,
      String orderName,
      String pgTransactionId,
      String method,
      String cardNumber,
      String cardCompany,
      Integer installmentMonths,
      BigDecimal baseAmount,
      BigDecimal couponDiscount,
      String couponName,
      BigDecimal pointDiscount,
      BigDecimal fee,
      BigDecimal preSettlementFee,
      boolean cancelable,
      BigDecimal vat,
      BigDecimal finalAmount,
      String status,
      String receiptUrl,
      LocalDateTime approvedAt,
      LocalDateTime transferredAt,
      LocalDateTime cancelledAt,
      LocalDateTime createdAt,
      BigDecimal rentAmount,
      BigDecimal managementFee,
      BigDecimal feeRate,
      String tenantName,
      String recipientName,
      String bankName,
      String accountNumber,
      String propertyAddress,
      String propertyAddressDetail,
      Integer paymentDay,
      java.time.LocalDate nextPaymentDate,
      String paymentType) {
    this.id = id;
    this.userId = userId;
    this.contractId = contractId;
    this.orderId = orderId;
    this.orderName = orderName;
    this.pgTransactionId = pgTransactionId;
    this.method = method;
    this.cardNumber = cardNumber;
    this.cardCompany = cardCompany;
    this.installmentMonths = installmentMonths;
    this.baseAmount = baseAmount;
    this.couponDiscount = couponDiscount;
    this.couponName = couponName;
    this.pointDiscount = pointDiscount;
    this.fee = fee;
    this.preSettlementFee = preSettlementFee;
    this.cancelable = cancelable;
    this.vat = vat;
    this.finalAmount = finalAmount;
    this.status = status;
    this.receiptUrl = receiptUrl;
    this.approvedAt = approvedAt;
    this.transferredAt = transferredAt;
    this.cancelledAt = cancelledAt;
    this.createdAt = createdAt;
    this.rentAmount = rentAmount;
    this.managementFee = managementFee;
    this.feeRate = feeRate;
    this.tenantName = tenantName;
    this.recipientName = recipientName;
    this.bankName = bankName;
    this.accountNumber = accountNumber;
    this.propertyAddress = propertyAddress;
    this.propertyAddressDetail = propertyAddressDetail;
    this.paymentDay = paymentDay;
    this.nextPaymentDate = nextPaymentDate;
    this.paymentType = paymentType;
  }
}
