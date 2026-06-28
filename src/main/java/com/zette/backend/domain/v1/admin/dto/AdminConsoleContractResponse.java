package com.zette.backend.domain.v1.admin.dto;

import com.zette.backend.domain.v1.contract.entity.Contract;
import com.zette.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.zette.backend.domain.v1.contract.entity.Contract.ReviewStage;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import lombok.Builder;
import lombok.Getter;

/**
 * 어드민 SPA(figma.site)의 Contract 인터페이스와 1:1 매핑.
 *
 * <pre>{ id:'C...', memberCode, contractType, lessorName, lesseeName, propertyAddress,
 *   monthlyRent, managementFee, contractStartDate, contractEndDate, submittedAt, status,
 *   reviewedAt?, rejectReason?, fileName }</pre>
 *
 * <p>status 매핑:
 *
 * <ul>
 *   <li>reviewStage MANUAL_REJECTED, 또는 ContractStatus CANCELLED → 'rejected'
 *   <li>reviewStage MANUAL_APPROVED / AUTO_PASSED, 또는 ContractStatus SCHEDULED / TRANSFERRING /
 *       PAID / REGISTERED → 'approved'
 *   <li>그 외 (DRAFT / REVIEW_PENDING / reviewStage PENDING / AUTO_FAILED) → 'pending'. AUTO_FAILED 는
 *       AI 보류(관리자 수동 검수 대기)이며 manualReviewRequired=true 로 구분된다.
 * </ul>
 *
 * <p>contractType 매핑: isCorporate=true → 'business', isExtended=true → 'extension', 둘 다 false →
 * 'lease'.
 */
@Getter
@Builder
public class AdminConsoleContractResponse {

  private static final DateTimeFormatter DATETIME =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

  private String id;
  private String memberCode;
  private String contractType; // lease | extension | business
  private String lessorName;
  private String lesseeName;
  private String propertyAddress;
  private Long monthlyRent;
  private Long managementFee;
  private String contractStartDate; // yyyy-MM-dd
  private String contractEndDate;
  private String submittedAt;
  private String status; // pending | approved | rejected
  private String reviewedAt;
  private String rejectReason;
  private String fileName;

  /**
   * 검수 단계 enum 명 그대로 노출 (PENDING/AUTO_PASSED/AUTO_FAILED/MANUAL_APPROVED/MANUAL_REJECTED). 프론트가 이
   * 값으로 "AI 승인"(AUTO_PASSED)·"수동 검수 필요"(AUTO_FAILED) 등을 파생한다.
   */
  private String reviewStage;

  public static AdminConsoleContractResponse from(Contract c) {
    return AdminConsoleContractResponse.builder()
        .id("C" + String.format("%08d", c.getId()))
        .memberCode(c.getUser() != null ? c.getUser().getMemberCode() : null)
        .contractType(mapType(c.getIsCorporate(), c.getIsExtended()))
        .lessorName(c.getLandlordName())
        .lesseeName(c.getTenantName())
        .propertyAddress(buildAddress(c.getPropertyAddress(), c.getPropertyAddressDetail()))
        .monthlyRent(c.getRentAmount() != null ? c.getRentAmount().longValue() : 0L)
        .managementFee(c.getManagementFee() != null ? c.getManagementFee().longValue() : 0L)
        .contractStartDate(
            c.getContractStartDate() != null ? c.getContractStartDate().toString() : null)
        .contractEndDate(c.getContractEndDate() != null ? c.getContractEndDate().toString() : null)
        .submittedAt(formatDateTime(c.getCreatedAt()))
        .status(mapStatus(c.getStatus(), c.getReviewStage()))
        .reviewedAt(formatDateTime(c.getReviewedAt()))
        .rejectReason(pickRejectReason(c))
        .fileName(buildFileName(c))
        .reviewStage(c.getReviewStage() != null ? c.getReviewStage().name() : null)
        .build();
  }

  private static String mapType(Boolean isCorporate, Boolean isExtended) {
    if (Boolean.TRUE.equals(isCorporate)) return "business";
    if (Boolean.TRUE.equals(isExtended)) return "extension";
    return "lease";
  }

  private static String buildAddress(String base, String detail) {
    if (base == null) return null;
    if (detail == null || detail.isBlank()) return base;
    return base + " " + detail;
  }

  private static String mapStatus(ContractStatus status, ReviewStage stage) {
    // AUTO_FAILED 는 "최종 반려"가 아니라 "AI 보류 → 관리자 수동 검수 대기" 이므로 pending 으로 본다.
    // (manualReviewRequired=true 로 별도 표시되며 승인/반려 액션 대상이 된다.)
    if (status == ContractStatus.CANCELLED || stage == ReviewStage.MANUAL_REJECTED) {
      return "rejected";
    }
    if (stage == ReviewStage.MANUAL_APPROVED
        || stage == ReviewStage.AUTO_PASSED
        || status == ContractStatus.SCHEDULED
        || status == ContractStatus.TRANSFERRING
        || status == ContractStatus.PAID
        || status == ContractStatus.REGISTERED) {
      return "approved";
    }
    return "pending";
  }

  private static String pickRejectReason(Contract c) {
    if (c.getReviewComment() != null && !c.getReviewComment().isBlank())
      return c.getReviewComment();
    return c.getAiFailReason();
  }

  /** 파일명: contract_file_url 의 마지막 path segment → 없으면 "{landlord}_{tenant}.pdf". */
  private static String buildFileName(Contract c) {
    String url = c.getContractFileUrl();
    if (url != null && !url.isBlank()) {
      int slash = url.lastIndexOf('/');
      String tail = slash >= 0 ? url.substring(slash + 1) : url;
      int q = tail.indexOf('?');
      if (q >= 0) tail = tail.substring(0, q);
      if (!tail.isBlank()) return tail;
    }
    String tenant = c.getTenantName() != null ? c.getTenantName() : "임차인";
    return "임대차계약서_" + tenant + ".pdf";
  }

  private static String formatDateTime(LocalDateTime t) {
    return t != null ? t.format(DATETIME) : null;
  }
}
