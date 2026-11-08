package com.easyrent.backend.domain.v1.contract.dto.response;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.contract.entity.Contract.PaymentType;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 홈 배너 등 계약 목록용 - id당 한 건, address / amount(문자열) / nextPayDate / isCorporate / isRecurring */
@Getter
@Setter
@NoArgsConstructor
public class ContractListResponse {

  private Long id;
  private Long paymentId;
  private String address;
  private String amount;
  private String nextPayDate;
  private String paymentDateLabel;
  private Boolean isCorporate;
  private Boolean isRecurring;
  private String propertyAddressAlias;
  private ContractStatus status;

  /** 홈 카드 정렬용 raw 납부일 (ISO YYYY-MM-DD). 프론트 date 비교용 — 표시용 nextPayDate 와 별도. */
  private LocalDate nextPaymentDate;

  /** 홈 카드 정렬용 마지막 상태 전환 시각. status 별 소스가 다름 (§calculateStateChangedAt 참고). */
  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ssXXX", timezone = "Asia/Seoul")
  private Instant stateChangedAt;

  private boolean transferFailed;

  private static final DateTimeFormatter NEXT_PAY_DATE_FORMAT =
      DateTimeFormatter.ofPattern("yyyy.MM.dd", Locale.KOREA);

  @Builder
  public ContractListResponse(
      Long id,
      Long paymentId,
      String address,
      String amount,
      String nextPayDate,
      String paymentDateLabel,
      Boolean isCorporate,
      Boolean isRecurring,
      String propertyAddressAlias,
      ContractStatus status,
      LocalDate nextPaymentDate,
      Instant stateChangedAt) {
    this.id = id;
    this.paymentId = paymentId;
    this.address = address;
    this.amount = amount;
    this.nextPayDate = nextPayDate;
    this.paymentDateLabel = paymentDateLabel;
    this.isCorporate = isCorporate != null ? isCorporate : false;
    this.isRecurring = isRecurring != null ? isRecurring : false;
    this.propertyAddressAlias = propertyAddressAlias;
    this.status = status;
    this.nextPaymentDate = nextPaymentDate;
    this.stateChangedAt = stateChangedAt;
  }

  public static ContractListResponse from(Contract contract) {
    return from(contract, null, null);
  }

  public static ContractListResponse from(
      Contract contract, Long paymentId, Payment latestPayment) {
    BigDecimal finalAmount =
        contract
            .getRentAmount()
            .add(
                contract.getManagementFee() != null
                    ? contract.getManagementFee()
                    : BigDecimal.ZERO);
    ContractListResponse response =
        ContractListResponse.builder()
            .id(contract.getId())
            .paymentId(paymentId)
            .address(contract.getPropertyAddress())
            .amount(formatAmount(finalAmount))
            .nextPayDate(calculateNextPayDateStr(contract))
            .paymentDateLabel(
                contract.getPaymentType() == PaymentType.RECURRING ? "다음 결제일" : "결제 예정일")
            .isCorporate(contract.getIsCorporate() != null ? contract.getIsCorporate() : false)
            .isRecurring(PaymentType.RECURRING == contract.getPaymentType())
            .propertyAddressAlias(contract.getPropertyAddressAlias())
            .status(contract.getStatus())
            .nextPaymentDate(contract.getNextPaymentDate())
            .stateChangedAt(calculateStateChangedAt(contract, latestPayment))
            .build();
    response.setTransferFailed(
        latestPayment != null
            && latestPayment.getTransferredAt() == null
            && latestPayment.getTransferFailedAt() != null
            && (contract.getStatus() == ContractStatus.SCHEDULED
                || contract.getStatus() == ContractStatus.TRANSFERRING));
    return response;
  }

  /**
   * 상태 전환 시각 — 홈 카드 tie-break 용. status 별 소스:
   *
   * <ul>
   *   <li>PAID → latestPayment.transferredAt (송금 완료 시점)
   *   <li>SCHEDULED → latestPayment.approvedAt (PG 결제 승인 시점)
   *   <li>TRANSFERRING → nextPaymentDate 자정 (KST) — 자정 sweep 시점
   *   <li>DRAFT → contract.createdAt
   *   <li>그 외(REGISTERED/REVIEW_PENDING/CANCELLED) → contract.updatedAt
   * </ul>
   */
  private static Instant calculateStateChangedAt(Contract contract, Payment latestPayment) {
    ContractStatus status = contract.getStatus();
    if (status == ContractStatus.PAID
        && latestPayment != null
        && latestPayment.getTransferredAt() != null) {
      return latestPayment.getTransferredAt().atZone(ZoneId.of("Asia/Seoul")).toInstant();
    }
    if (status == ContractStatus.SCHEDULED
        && latestPayment != null
        && latestPayment.getApprovedAt() != null) {
      return latestPayment.getApprovedAt().atZone(ZoneId.of("Asia/Seoul")).toInstant();
    }
    if (status == ContractStatus.TRANSFERRING && contract.getNextPaymentDate() != null) {
      return contract.getNextPaymentDate().atStartOfDay(ZoneId.of("Asia/Seoul")).toInstant();
    }
    if (status == ContractStatus.DRAFT && contract.getCreatedAt() != null) {
      return contract.getCreatedAt().atZone(ZoneId.of("Asia/Seoul")).toInstant();
    }
    return contract.getUpdatedAt() != null
        ? contract.getUpdatedAt().atZone(ZoneId.of("Asia/Seoul")).toInstant()
        : null;
  }

  private static String formatAmount(BigDecimal value) {
    if (value == null) return "";
    return String.format(Locale.US, "%,d", value.longValue());
  }

  private static String calculateNextPayDateStr(Contract contract) {
    LocalDate next = contract.getNextPaymentDate();
    if (next == null) return "-";
    return next.format(NEXT_PAY_DATE_FORMAT);
  }
}
