package com.easyrent.backend.domain.v1.contract.dto.response;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.contract.entity.Contract.PaymentType;
import com.fasterxml.jackson.annotation.JsonFormat;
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
public class ContractResponse {

  private Long id;
  private Long userId;
  private String tenantName;
  private String landlordName;
  private String landlordPhone;
  private String landlordBankName;
  private String landlordAccountNumber;
  private String landlordDepositorName;
  private String propertyAddress;
  private String propertyAddressDetail;
  private String propertyAddressAlias;
  private Boolean isCorporate;
  private String propertyType;
  private BigDecimal rentAmount;
  private BigDecimal managementFee;
  private BigDecimal contractRentAmount;
  private Boolean isExtended;
  private BigDecimal discountRate;
  private BigDecimal finalAmount;
  private PaymentType paymentType;
  private Integer paymentDay;
  private LocalDate nextPaymentDate;
  private String paymentDateLabel;
  private String paymentDateDisplay;
  private ContractStatus status;

  /** 반려 사유 — 검수 반려(review_comment) 시에만 값. 사용자 앱 계약 상세에서 상시 확인용. */
  private String rejectReason;

  private Integer renewalCount;
  private Boolean autoRenewal;
  private String contractFileUrl;
  private String extensionFileUrl;
  private String businessFileUrl;
  private boolean transferFailed;

  /** 송금 실패 후 아직 취소하지 않은 결제 id — 값이 있으면 계좌 수정 전에 이 결제를 먼저 취소해야 한다. */
  private Long cancelRequiredPaymentId;

  // 선정산(당일/주말·공휴일·연휴 결제) — getContract 에서 PreSettlementService 로 채움
  private Boolean isPreSettlement;

  /** 선정산이 꺼져 있어 지금은 결제할 수 없는 계약(당일 송금·납부일까지 영업일 없음). */
  private Boolean paymentBlocked;

  private String preSettlementType;
  private BigDecimal preSettlementFeeRate;
  private BigDecimal preSettlementFee;

  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime createdAt;

  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime updatedAt;

  @Builder
  public ContractResponse(
      Long id,
      Long userId,
      String tenantName,
      String landlordName,
      String landlordPhone,
      String landlordBankName,
      String landlordAccountNumber,
      String landlordDepositorName,
      String propertyAddress,
      String propertyAddressDetail,
      String propertyAddressAlias,
      Boolean isCorporate,
      String propertyType,
      BigDecimal rentAmount,
      BigDecimal managementFee,
      BigDecimal contractRentAmount,
      Boolean isExtended,
      BigDecimal discountRate,
      BigDecimal finalAmount,
      PaymentType paymentType,
      Integer paymentDay,
      LocalDate nextPaymentDate,
      String paymentDateLabel,
      String paymentDateDisplay,
      ContractStatus status,
      Integer renewalCount,
      Boolean autoRenewal,
      String contractFileUrl,
      String extensionFileUrl,
      String businessFileUrl,
      LocalDateTime createdAt,
      LocalDateTime updatedAt) {
    this.id = id;
    this.userId = userId;
    this.tenantName = tenantName;
    this.landlordName = landlordName;
    this.landlordPhone = landlordPhone;
    this.landlordBankName = landlordBankName;
    this.landlordAccountNumber = landlordAccountNumber;
    this.landlordDepositorName = landlordDepositorName;
    this.propertyAddress = propertyAddress;
    this.propertyAddressDetail = propertyAddressDetail;
    this.propertyAddressAlias = propertyAddressAlias;
    this.isCorporate = isCorporate;
    this.propertyType = propertyType;
    this.rentAmount = rentAmount;
    this.managementFee = managementFee;
    this.contractRentAmount = contractRentAmount;
    this.isExtended = isExtended;
    this.discountRate = discountRate;
    this.finalAmount = finalAmount;
    this.paymentType = paymentType;
    this.paymentDay = paymentDay;
    this.nextPaymentDate = nextPaymentDate;
    this.paymentDateLabel = paymentDateLabel;
    this.paymentDateDisplay = paymentDateDisplay;
    this.status = status;
    this.renewalCount = renewalCount;
    this.autoRenewal = autoRenewal;
    this.contractFileUrl = contractFileUrl;
    this.extensionFileUrl = extensionFileUrl;
    this.businessFileUrl = businessFileUrl;
    this.createdAt = createdAt;
    this.updatedAt = updatedAt;
  }

  public static ContractResponse from(Contract contract) {
    BigDecimal finalAmount =
        contract
            .getRentAmount()
            .add(
                contract.getManagementFee() != null
                    ? contract.getManagementFee()
                    : BigDecimal.ZERO);
    ContractResponse response =
        ContractResponse.builder()
            .id(contract.getId())
            .userId(contract.getUser().getId())
            .tenantName(contract.getTenantName())
            .landlordName(contract.getLandlordName())
            .landlordPhone(formatPhone(contract.getLandlordPhone()))
            .landlordBankName(contract.getLandlordBankName())
            .landlordAccountNumber(contract.getLandlordAccountNumber())
            .landlordDepositorName(contract.getLandlordDepositorName())
            .propertyAddress(contract.getPropertyAddress())
            .propertyAddressDetail(contract.getPropertyAddressDetail())
            .propertyAddressAlias(contract.getPropertyAddressAlias())
            .isCorporate(contract.getIsCorporate() != null ? contract.getIsCorporate() : false)
            .propertyType(contract.getPropertyType())
            .rentAmount(contract.getRentAmount())
            .managementFee(contract.getManagementFee())
            .contractRentAmount(contract.getContractRentAmount())
            .isExtended(contract.getIsExtended() != null ? contract.getIsExtended() : false)
            .discountRate(contract.getDiscountRate())
            .finalAmount(finalAmount)
            .paymentType(contract.getPaymentType())
            .paymentDay(contract.getPaymentDay())
            .nextPaymentDate(contract.getNextPaymentDate())
            .paymentDateLabel(
                contract.getPaymentType() == PaymentType.RECURRING ? "다음 결제일" : "예정 결제일")
            .paymentDateDisplay(calculatePaymentDateDisplay(contract))
            .status(contract.getStatus())
            .renewalCount(contract.getRenewalCount())
            .autoRenewal(contract.getAutoRenewal())
            .contractFileUrl(contract.getContractFileUrl())
            .extensionFileUrl(contract.getExtensionFileUrl())
            .businessFileUrl(contract.getBusinessFileUrl())
            .createdAt(contract.getCreatedAt())
            .updatedAt(contract.getUpdatedAt())
            .build();
    // 반려(MANUAL_REJECTED) 건에서만 사유를 노출한다. 승인/대기 건의 코멘트는 반려 사유가 아니다.
    if (contract.getReviewStage()
            == com.easyrent.backend.domain.v1.contract.entity.Contract.ReviewStage.MANUAL_REJECTED
        && contract.getReviewComment() != null
        && !contract.getReviewComment().isBlank()) {
      response.setRejectReason(contract.getReviewComment());
    }
    return response;
  }

  private static String formatPhone(String phone) {
    if (phone == null || phone.length() < 8) {
      return phone;
    }
    if (phone.contains("-")) {
      return phone;
    }
    return phone.substring(0, 3) + "-" + phone.substring(3, 7) + "-" + phone.substring(7);
  }

  private static String calculatePaymentDateDisplay(Contract contract) {
    if (contract.getNextPaymentDate() == null) return "-";
    return contract
        .getNextPaymentDate()
        .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd"));
  }
}
