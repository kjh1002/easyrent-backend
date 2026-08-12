package com.easyrent.backend.domain.v1.contract.dto.request;

import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.contract.entity.Contract.PaymentType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class UpdateContractRequest {

  /** 통장 표시 이름 (임차인) */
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

  @DecimalMin(value = "0", message = "월세는 0 이상이어야 합니다.")
  private BigDecimal rentAmount;

  @DecimalMin(value = "0", message = "관리비는 0 이상이어야 합니다.")
  private BigDecimal managementFee;

  private BigDecimal contractRentAmount;
  private Boolean isExtended;

  private Boolean autoRenewal;

  @Min(value = 1, message = "결제일은 1~28일 사이여야 합니다.")
  @Max(value = 28, message = "결제일은 1~28일 사이여야 합니다.")
  private Integer paymentDay;

  /** 결제 유형 (RECURRING / ONE_TIME) */
  private PaymentType paymentType;

  /** 일회성 결제일 (ONE_TIME 타입으로 변경 시 사용) */
  private LocalDate oneTimePaymentDate;

  private String contractFileUrl;

  /** 계약 연장 확인서 교체 시 새 fileUrl */
  private String extensionFileUrl;

  /** 사업자 등록증 교체 시 새 fileUrl */
  private String businessFileUrl;

  /** 검증 완료 후 상태 변경 (SCHEDULED 등) */
  private ContractStatus status;

  @Builder
  public UpdateContractRequest(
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
      Boolean autoRenewal,
      Integer paymentDay,
      PaymentType paymentType,
      LocalDate oneTimePaymentDate,
      String contractFileUrl,
      String extensionFileUrl,
      String businessFileUrl,
      ContractStatus status) {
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
    this.autoRenewal = autoRenewal;
    this.paymentDay = paymentDay;
    this.paymentType = paymentType;
    this.oneTimePaymentDate = oneTimePaymentDate;
    this.contractFileUrl = contractFileUrl;
    this.extensionFileUrl = extensionFileUrl;
    this.businessFileUrl = businessFileUrl;
    this.status = status;
  }
}
