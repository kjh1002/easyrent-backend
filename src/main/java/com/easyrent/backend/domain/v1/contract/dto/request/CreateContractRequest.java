package com.easyrent.backend.domain.v1.contract.dto.request;

import com.easyrent.backend.domain.v1.contract.entity.Contract.PaymentType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class CreateContractRequest {

  /** 임차인 이름 */
  private String tenantName;

  @NotBlank(message = "집주인 이름은 필수입니다.")
  private String landlordName;

  private String landlordPhone;

  /** 집주인 은행명 */
  private String landlordBankName;

  /** 집주인 계좌번호 */
  private String landlordAccountNumber;

  /** 예금주명 (집주인과 다를 수 있음) */
  private String landlordDepositorName;

  @NotBlank(message = "주소는 필수입니다.")
  private String propertyAddress;

  /** 상세주소 (예: 104동 102호). null 가능(선택) */
  private String propertyAddressDetail;

  /** 주소 별칭 (예: 우리 집) */
  private String propertyAddressAlias;

  /** 집주인 법인 여부 */
  private Boolean isCorporate = false;

  /** 건물 유형 (예: 아파트, 오피스텔) */
  private String propertyType;

  @NotNull(message = "월세 금액은 필수입니다.")
  @DecimalMin(value = "1", message = "월세는 0보다 커야 합니다.")
  private BigDecimal rentAmount;

  @DecimalMin(value = "0", message = "관리비는 0 이상이어야 합니다.")
  private BigDecimal managementFee = BigDecimal.ZERO;

  /** 계약서 상 월세 금액 (실제 월세와 다를 수 있음) */
  private BigDecimal contractRentAmount;

  /** 계약 연장 여부 */
  private Boolean isExtended = false;

  private LocalDate contractStartDate;

  private LocalDate contractEndDate;

  @NotNull(message = "결제 유형은 필수입니다.")
  private PaymentType paymentType;

  /** 자동 결제일 (RECURRING 타입일 때 사용, 1~28일) */
  @Min(value = 1, message = "결제일은 1~28일 사이여야 합니다.")
  @Max(value = 28, message = "결제일은 1~28일 사이여야 합니다.")
  private Integer paymentDay;

  /** 일회성 결제일 (ONE_TIME 타입일 때 사용) */
  private LocalDate oneTimePaymentDate;

  private String contractFileUrl;

  /** 계약 연장 확인서 파일 URL */
  private String extensionFileUrl;

  /** 사업자 등록증 파일 URL */
  private String businessFileUrl;

  @Builder
  public CreateContractRequest(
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
      PaymentType paymentType,
      Integer paymentDay,
      LocalDate oneTimePaymentDate,
      String contractFileUrl,
      String extensionFileUrl,
      String businessFileUrl) {
    this.tenantName = tenantName;
    this.landlordName = landlordName;
    this.landlordPhone = landlordPhone;
    this.landlordBankName = landlordBankName;
    this.landlordAccountNumber = landlordAccountNumber;
    this.landlordDepositorName = landlordDepositorName;
    this.propertyAddress = propertyAddress;
    this.propertyAddressDetail = propertyAddressDetail;
    this.propertyAddressAlias = propertyAddressAlias;
    this.isCorporate = isCorporate != null ? isCorporate : false;
    this.propertyType = propertyType;
    this.rentAmount = rentAmount;
    this.managementFee = managementFee != null ? managementFee : BigDecimal.ZERO;
    this.contractRentAmount = contractRentAmount;
    this.isExtended = isExtended != null ? isExtended : false;
    this.paymentType = paymentType;
    this.paymentDay = paymentDay;
    this.oneTimePaymentDate = oneTimePaymentDate;
    this.contractFileUrl = contractFileUrl;
    this.extensionFileUrl = extensionFileUrl;
    this.businessFileUrl = businessFileUrl;
  }
}
