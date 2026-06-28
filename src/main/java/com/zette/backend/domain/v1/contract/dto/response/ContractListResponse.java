package com.zette.backend.domain.v1.contract.dto.response;

import com.zette.backend.domain.v1.contract.entity.Contract;
import com.zette.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.zette.backend.domain.v1.contract.entity.Contract.PaymentType;
import java.math.BigDecimal;
import java.time.LocalDate;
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
      ContractStatus status) {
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
  }

  public static ContractListResponse from(Contract contract) {
    return from(contract, null);
  }

  public static ContractListResponse from(Contract contract, Long paymentId) {
    BigDecimal finalAmount =
        contract
            .getRentAmount()
            .add(
                contract.getManagementFee() != null
                    ? contract.getManagementFee()
                    : BigDecimal.ZERO);
    LocalDate next = contract.getNextPaymentDate();
    return ContractListResponse.builder()
        .id(contract.getId())
        .paymentId(paymentId)
        .address(contract.getPropertyAddress())
        .amount(formatAmount(finalAmount))
        .nextPayDate(calculateNextPayDateStr(contract))
        .paymentDateLabel(contract.getPaymentType() == PaymentType.RECURRING ? "다음 결제일" : "결제 예정일")
        .isCorporate(contract.getIsCorporate() != null ? contract.getIsCorporate() : false)
        .isRecurring(PaymentType.RECURRING == contract.getPaymentType())
        .propertyAddressAlias(contract.getPropertyAddressAlias())
        .status(contract.getStatus())
        .build();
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
