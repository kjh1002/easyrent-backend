package com.easyrent.backend.domain.v1.admin.dto;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ReviewStage;
import com.easyrent.backend.global.util.MaskingUtil;
import java.math.BigDecimal;
import java.time.LocalDate;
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
  private Long complexId;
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

  /** 검수 메모 — 승인/대기 건의 관리자 코멘트(반려가 아닌 경우). 반려 사유와 구분해 표시한다. */
  private String reviewComment;

  private String fileName;

  private String businessFileName;

  private String extensionFileName;

  /**
   * 검수 단계 enum 명 그대로 노출 (PENDING/AUTO_PASSED/AUTO_FAILED/MANUAL_APPROVED/MANUAL_REJECTED). 프론트가 이
   * 값으로 "AI 승인"(AUTO_PASSED)·"수동 검수 필요"(AUTO_FAILED) 등을 파생한다.
   */
  private String reviewStage;

  // ── 계약서 검수 상세(모달)에서 원본 계약서와 대조하는 사용자 입력 항목 ─────────────────
  // 목록/부트스트랩 응답에도 포함되지만, 계좌번호만은 마스킹된 값만 노출한다(전체 값은 별도 열람 API).

  /** 입금 은행명 */
  private String landlordBankName;

  /** 예금주명 (임대인과 다를 수 있음) */
  private String landlordDepositorName;

  /** 임대인 계좌번호 — 마스킹된 값(****-****-**34). 전체 값은 /admin/contracts/{id}/landlord-account 로만. */
  private String landlordAccountMasked;

  /** 임대인 연락처 — 마스킹(010-****-5678) */
  private String landlordPhone;

  /** 상세주소 (예: 104동 102호) */
  private String propertyAddressDetail;

  /** 주소 별칭 원값 (home | store | etc). 한글 변환은 프론트 담당. */
  private String propertyAddressAlias;

  /** 납부 유형 (RECURRING | ONE_TIME) */
  private String paymentType;

  /** 정기 납부일 (1~28) */
  private Integer paymentDay;

  /** 다음 납부 예정일 (yyyy-MM-dd) */
  private String nextPaymentDate;

  /** 계약서 상 월세 금액 (실제 청구 월세와 다를 수 있음). 미입력 시 null. */
  private Long contractRentAmount;

  /** 사업자 여부 */
  private Boolean isCorporate;

  /** 계약 연장 여부 */
  private Boolean isExtended;

  /** 계좌번호 복호화 없이 변환 (마스킹 계좌는 null). */
  public static AdminConsoleContractResponse from(Contract c) {
    return from(c, null);
  }

  /**
   * 계약 → 어드민 응답 변환.
   *
   * @param landlordAccountMasked 이미 마스킹된 임대인 계좌번호. 복호화는 호출부(서비스)가 담당하며 평문은 여기까지 오지 않는다.
   */
  public static AdminConsoleContractResponse from(Contract c, String landlordAccountMasked) {
    String mapped = mapStatus(c.getStatus(), c.getReviewStage());
    return AdminConsoleContractResponse.builder()
        .id("C" + String.format("%08d", c.getId()))
        .complexId(c.getComplexId())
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
        .status(mapped)
        .reviewedAt(formatDateTime(c.getReviewedAt()))
        // 반려 사유는 실제 반려(rejected) 건에서만 노출한다. 승인/대기 건의 review_comment 나
        // ai_fail_reason 을 반려 사유로 표시하면(승인인데 "반려 사유" 라벨) 오해를 부른다.
        .rejectReason("rejected".equals(mapped) ? pickRejectReason(c) : null)
        // 승인/대기 건의 관리자 코멘트는 "검수 메모"로 별도 노출.
        .reviewComment("rejected".equals(mapped) ? null : blankToNull(c.getReviewComment()))
        .fileName(buildFileName(c))
        .businessFileName(fileNameOf(c.getBusinessFileUrl()))
        .extensionFileName(fileNameOf(c.getExtensionFileUrl()))
        .reviewStage(c.getReviewStage() != null ? c.getReviewStage().name() : null)
        .landlordBankName(c.getLandlordBankName())
        .landlordDepositorName(c.getLandlordDepositorName())
        .landlordAccountMasked(landlordAccountMasked)
        .landlordPhone(maskPhoneSafely(c.getLandlordPhone()))
        .propertyAddressDetail(c.getPropertyAddressDetail())
        .propertyAddressAlias(c.getPropertyAddressAlias())
        .paymentType(c.getPaymentType() != null ? c.getPaymentType().name() : null)
        .paymentDay(c.getPaymentDay())
        .nextPaymentDate(formatDate(c.getNextPaymentDate()))
        .contractRentAmount(toLong(c.getContractRentAmount()))
        .isCorporate(Boolean.TRUE.equals(c.getIsCorporate()))
        .isExtended(Boolean.TRUE.equals(c.getIsExtended()))
        .build();
  }

  /** 전화번호 마스킹 — 미입력(null/blank)은 마스킹 문자열 대신 null 로 두어 프론트가 "-" 로 표시하게 한다. */
  private static String maskPhoneSafely(String phone) {
    if (phone == null || phone.isBlank()) return null;
    return MaskingUtil.maskPhone(phone);
  }

  private static Long toLong(BigDecimal value) {
    return value != null ? value.longValue() : null;
  }

  private static String formatDate(LocalDate date) {
    return date != null ? date.toString() : null;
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
    // 반려는 관리자가 명시적으로 반려한 경우(MANUAL_REJECTED)만.
    // CANCELLED 라도 검수를 통과(AUTO_PASSED/MANUAL_APPROVED)한 뒤 결제취소/해지된 건은
    // 검수 관점에서 "반려"가 아니다 → 아래 승인 판정으로 넘긴다.
    if (stage == ReviewStage.MANUAL_REJECTED) {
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

  private static String blankToNull(String v) {
    return (v == null || v.isBlank()) ? null : v;
  }

  private static String pickRejectReason(Contract c) {
    if (c.getReviewComment() != null && !c.getReviewComment().isBlank())
      return c.getReviewComment();
    return c.getAiFailReason();
  }

  /** 파일명: contract_file_url 의 마지막 path segment → 없으면 "{landlord}_{tenant}.pdf". */
  private static String buildFileName(Contract c) {
    String name = fileNameOf(c.getContractFileUrl());
    if (name != null) return name;
    String tenant = c.getTenantName() != null ? c.getTenantName() : "임차인";
    return "임대차계약서_" + tenant + ".pdf";
  }

  private static String fileNameOf(String url) {
    if (url == null || url.isBlank()) return null;
    int q = url.indexOf('?');
    String path =
        java.net.URLDecoder.decode(
            q >= 0 ? url.substring(0, q) : url, java.nio.charset.StandardCharsets.UTF_8);
    String tail = path.substring(path.lastIndexOf('/') + 1);
    return tail.isBlank() ? null : tail;
  }

  private static String formatDateTime(LocalDateTime t) {
    return t != null ? t.format(DATETIME) : null;
  }
}
