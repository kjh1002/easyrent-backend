package com.easyrent.backend.domain.v1.admin.dto;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Getter;

/** 관리자 수동 검수 대기열 / 상세 응답 항목. */
@Getter
@Builder
public class AdminContractReviewItemResponse {

  private Long contractId;
  private Long userId;
  private String userName;
  private String tenantName;
  private String landlordName;
  private String propertyAddress;
  private BigDecimal rentAmount;
  private String aiFailReason;
  private String reviewStage;
  private String status;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;

  public static AdminContractReviewItemResponse from(Contract c) {
    return AdminContractReviewItemResponse.builder()
        .contractId(c.getId())
        .userId(c.getUser() != null ? c.getUser().getId() : null)
        .userName(c.getUser() != null ? c.getUser().getName() : null)
        .tenantName(c.getTenantName())
        .landlordName(c.getLandlordName())
        .propertyAddress(c.getPropertyAddress())
        .rentAmount(c.getRentAmount())
        .aiFailReason(c.getAiFailReason())
        .reviewStage(c.getReviewStage() != null ? c.getReviewStage().name() : null)
        .status(c.getStatus() != null ? c.getStatus().name() : null)
        .createdAt(c.getCreatedAt())
        .updatedAt(c.getUpdatedAt())
        .build();
  }
}
