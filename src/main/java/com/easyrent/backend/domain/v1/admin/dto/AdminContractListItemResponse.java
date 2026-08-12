package com.easyrent.backend.domain.v1.admin.dto;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Getter;

/**
 * 관리자 계약 목록 응답 항목.
 *
 * <p>Page&lt;Contract&gt; 직접 직렬화는 임대인 계좌(AES) · Hibernate 프록시까지 노출하므로 화이트리스트 DTO 로 교체.
 */
@Getter
@Builder
public class AdminContractListItemResponse {

  private Long id;
  private String status;
  private String reviewStage;
  private String aiFailReason;
  private String reviewComment;
  private LocalDateTime reviewedAt;
  private Long reviewedBy;

  private Long userId;
  private String userName;
  private String userEmail;
  private String userPhone;

  private String tenantName;
  private String landlordName;
  private String landlordPhone;
  private String landlordBankName;
  private String landlordDepositorName;

  private String propertyAddress;
  private String propertyAddressDetail;
  private String propertyAddressAlias;
  private String propertyType;
  private Boolean isCorporate;

  private BigDecimal rentAmount;
  private BigDecimal managementFee;
  private BigDecimal contractRentAmount;
  private BigDecimal deposit;
  private BigDecimal discountRate;

  private LocalDate contractStartDate;
  private LocalDate contractEndDate;

  private String paymentType;
  private Integer paymentDay;
  private LocalDate nextPaymentDate;

  private Boolean autoRenewal;
  private Boolean isExtended;
  private Integer renewalCount;

  private Boolean hasContractFile;
  private Boolean hasExtensionFile;
  private Boolean hasBusinessFile;

  private LocalDateTime cancelledAt;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;

  public static AdminContractListItemResponse from(Contract c) {
    return AdminContractListItemResponse.builder()
        .id(c.getId())
        .status(c.getStatus() != null ? c.getStatus().name() : null)
        .reviewStage(c.getReviewStage() != null ? c.getReviewStage().name() : null)
        .aiFailReason(c.getAiFailReason())
        .reviewComment(c.getReviewComment())
        .reviewedAt(c.getReviewedAt())
        .reviewedBy(c.getReviewedBy())
        .userId(c.getUser() != null ? c.getUser().getId() : null)
        .userName(c.getUser() != null ? c.getUser().getName() : null)
        .userEmail(c.getUser() != null ? c.getUser().getEmail() : null)
        .userPhone(c.getUser() != null ? c.getUser().getPhone() : null)
        .tenantName(c.getTenantName())
        .landlordName(c.getLandlordName())
        .landlordPhone(c.getLandlordPhone())
        .landlordBankName(c.getLandlordBankName())
        .landlordDepositorName(c.getLandlordDepositorName())
        .propertyAddress(c.getPropertyAddress())
        .propertyAddressDetail(c.getPropertyAddressDetail())
        .propertyAddressAlias(c.getPropertyAddressAlias())
        .propertyType(c.getPropertyType())
        .isCorporate(c.getIsCorporate())
        .rentAmount(c.getRentAmount())
        .managementFee(c.getManagementFee())
        .contractRentAmount(c.getContractRentAmount())
        .deposit(c.getDeposit())
        .discountRate(c.getDiscountRate())
        .contractStartDate(c.getContractStartDate())
        .contractEndDate(c.getContractEndDate())
        .paymentType(c.getPaymentType() != null ? c.getPaymentType().name() : null)
        .paymentDay(c.getPaymentDay())
        .nextPaymentDate(c.getNextPaymentDate())
        .autoRenewal(c.getAutoRenewal())
        .isExtended(c.getIsExtended())
        .renewalCount(c.getRenewalCount())
        .hasContractFile(c.getContractFileUrl() != null && !c.getContractFileUrl().isBlank())
        .hasExtensionFile(c.getExtensionFileUrl() != null && !c.getExtensionFileUrl().isBlank())
        .hasBusinessFile(c.getBusinessFileUrl() != null && !c.getBusinessFileUrl().isBlank())
        .cancelledAt(c.getCancelledAt())
        .createdAt(c.getCreatedAt())
        .updatedAt(c.getUpdatedAt())
        .build();
  }
}
