package com.easyrent.backend.domain.v1.admin.dto;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentMethod;
import com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentStatus;
import com.easyrent.backend.domain.v1.payment.entity.TransferRequest;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import lombok.Builder;
import lombok.Getter;

/**
 * 어드민 SPA(figma.site)의 Transaction 인터페이스와 1:1 매핑.
 *
 * <pre>{ id:'T...', memberCode:'M...', amount, date, status, cardNumber, memo?, type,
 *   // 거래 상세 모달용 확장 필드 (TransactionDetailModal)
 *   paymentType, approvalNumber, paymentMethod, paymentDay, nextPaymentDate,
 *   rentAmount, managementFee, serviceFee, tenantAddress, payeeName, payeeBank, payeeAccount }
 * </pre>
 *
 * <p>status: COMPLETED → 'completed', PENDING → 'pending', FAILED → 'failed', CANCELED →
 * type='refund' 로 분리 표시(상태는 'completed').
 *
 * <p>확장 필드 출처: 금액 분해/주소/납부일/수취인은 연결된 {@link Contract} 에서, 결제수단/승인번호/수수료는 {@link Payment} 자체에서 가져옴.
 * figma 디자인이 하드코딩하던 값들을 실데이터로 대체.
 */
@Getter
@Builder
public class AdminConsoleTransactionResponse {

  private static final DateTimeFormatter DATETIME =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
  private static final DateTimeFormatter ISO_DATE = DateTimeFormatter.ISO_LOCAL_DATE;

  private String id;
  private String memberCode;
  private Long amount;
  private String date; // "yyyy-MM-dd HH:mm:ss"
  private String status; // completed | pending | failed
  private String cardNumber; // "**** **** **** 1234"
  private String memo;
  private String type; // payment | refund

  // ── 거래 상세 모달 확장 필드 ───────────────────────────────────────────────
  private String paymentType; // "정기 결제 (매월 자동)" | "일반 결제" | "환불"
  private String approvalNumber; // PG 승인번호
  private String cardApprovalNumber;
  private String paymentMethod; // "하나은행 신용카드"
  private String paymentDay; // "매월 5일"
  private String nextPaymentDate; // "yyyy-MM-dd"
  private Long rentAmount; // 월세 (계약서)
  private Long managementFee; // 관리비 (계약서)
  private Long serviceFee; // 수수료 (결제)
  private String tenantAddress; // "우리집 (서울특별시 강남구 ...)"
  private String depositorName;
  private boolean preSettlement;
  private boolean cancelRequested; // 사용자 취소 요청이 다날 취소 실패로 보류된 건
  private String cancelRequestedAt;
  private String cpid; // 다날 CPID — cancelRequested 건에만 (다날 취소 요청 메일 양식용)
  private String dueDate;
  private String payeeName; // 수취인(예금주)
  private String payeeBank; // 수취 은행
  private String payeeAccount; // 수취 계좌번호 — 마스킹된 값(****-****-1234)
  private Long contractId; // 계약 ID — '전체보기'가 /admin/contracts/{id}/landlord-account 호출에 사용

  // ── 빅스페이먼츠 송금/이체확인증 증빙 상태 ──────────────────────────────────
  /** 이체확인증 파일의 OCI object URL. 직접 열람 불가(비공개 버킷) — 열람은 서명 URL 발급 API 로. null = 미첨부. */
  private String transferReceiptUrl;

  /** 송금 완료 처리가 가능한 대기 상태인지 (결제 COMPLETED + 미송금 + 계약 TRANSFERRING). */
  private boolean canCompleteTransfer;

  private String transferFailedAt;
  private String transferFailReason;

  /** 임대인 송금이 완료됐는지 (transferredAt != null). */
  private boolean transferCompleted;

  /** 이체확인증 파일이 첨부됐는지. */
  private boolean hasReceipt;

  /** 빅스페이먼츠 결제코드 (증빙). */
  private String bigsPaymentCode;

  /** 이체확인증/결제코드 첨부 시각 (yyyy-MM-dd HH:mm:ss). */
  private String receiptUploadedAt;

  private String bigsTransferStatus;
  private String bigsTransferFailReason;

  /** 계좌 마스킹 없이 변환 (payeeAccount 는 null). */
  public static AdminConsoleTransactionResponse from(Payment p) {
    return from(p, null);
  }

  /**
   * 결제 → 어드민 거래 응답 변환.
   *
   * @param payeeAccountMasked 이미 마스킹된 수취(임대인) 계좌번호. 복호화는 호출부(서비스)가 담당하며 평문은 여기까지 오지 않는다.
   */
  public static AdminConsoleTransactionResponse from(Payment p, String payeeAccountMasked) {
    return from(p, payeeAccountMasked, null);
  }

  public static AdminConsoleTransactionResponse from(
      Payment p, String payeeAccountMasked, TransferRequest latestTransfer) {
    return from(p, payeeAccountMasked, latestTransfer, null);
  }

  public static AdminConsoleTransactionResponse from(
      Payment p, String payeeAccountMasked, TransferRequest latestTransfer, String cpid) {
    PaymentStatus s = p.getStatus();
    boolean cancelRequested = p.isCancelPending();
    boolean isRefund = s == PaymentStatus.CANCELED;
    Contract c = p.getContract();
    boolean transferCompleted = p.getTransferredAt() != null;
    boolean canCompleteTransfer =
        s == PaymentStatus.COMPLETED
            && p.getTransferredAt() == null
            && p.getCancelledAt() == null
            && !cancelRequested
            && c != null
            && (c.getStatus() == ContractStatus.SCHEDULED
                || c.getStatus() == ContractStatus.TRANSFERRING);
    return AdminConsoleTransactionResponse.builder()
        .id("T" + String.format("%010d", p.getId()))
        .memberCode(p.getUser() != null ? p.getUser().getMemberCode() : null)
        .amount(p.getFinalAmount() != null ? p.getFinalAmount().longValue() : 0L)
        .date(formatDateTime(p.getApprovedAt() != null ? p.getApprovedAt() : p.getCreatedAt()))
        .status(isRefund ? "completed" : mapStatus(s))
        .cardNumber(maskCardNumber(p.getCardNumber()))
        .memo(p.getOrderName())
        .type(isRefund ? "refund" : "payment")
        .paymentType(mapPaymentType(isRefund, c))
        .approvalNumber(p.getPgTransactionId())
        .cardApprovalNumber(p.getApprovalNumber())
        .paymentMethod(buildPaymentMethod(p))
        .paymentDay(buildPaymentDay(c))
        .nextPaymentDate(
            c != null && c.getNextPaymentDate() != null
                ? c.getNextPaymentDate().format(ISO_DATE)
                : null)
        .rentAmount(toLong(c != null ? c.getRentAmount() : null))
        .managementFee(toLong(c != null ? c.getManagementFee() : null))
        .serviceFee(toLong(p.getFee()))
        .tenantAddress(buildTenantAddress(c))
        .depositorName(c != null ? c.getTenantName() : null)
        .preSettlement(p.isPreSettlement())
        .cancelRequested(cancelRequested)
        .cancelRequestedAt(cancelRequested ? formatDateTime(p.getCancelRequestedAt()) : null)
        .cpid(cancelRequested ? cpid : null)
        .dueDate(
            p.getDueDate() != null
                ? p.getDueDate().format(ISO_DATE)
                : c != null && c.getNextPaymentDate() != null
                    ? c.getNextPaymentDate().format(ISO_DATE)
                    : null)
        .payeeName(c != null ? c.getLandlordDepositorName() : null)
        .payeeBank(c != null ? c.getLandlordBankName() : null)
        .payeeAccount(payeeAccountMasked)
        .contractId(c != null ? c.getId() : null)
        .transferReceiptUrl(p.getTransferReceiptUrl())
        .canCompleteTransfer(canCompleteTransfer)
        .transferFailedAt(transferCompleted ? null : formatDateTime(p.getTransferFailedAt()))
        .transferFailReason(transferCompleted ? null : p.getTransferFailReason())
        .transferCompleted(transferCompleted)
        .hasReceipt(p.getTransferReceiptUrl() != null)
        .bigsPaymentCode(p.getBigsPaymentCode())
        .receiptUploadedAt(formatDateTime(p.getReceiptUploadedAt()))
        .bigsTransferStatus(latestTransfer != null ? latestTransfer.getStatus().name() : null)
        .bigsTransferFailReason(latestTransfer != null ? latestTransfer.getFailReason() : null)
        .build();
  }

  private static String mapStatus(PaymentStatus s) {
    if (s == PaymentStatus.COMPLETED) return "completed";
    if (s == PaymentStatus.PENDING) return "pending";
    return "failed"; // FAILED
  }

  private static String mapPaymentType(boolean isRefund, Contract c) {
    if (isRefund) return "환불";
    // 월세 정기 납부는 paymentDay 가 설정돼 있으면 자동 정기 결제.
    if (c != null && c.getPaymentDay() != null) return "정기 결제 (매월 자동)";
    return "일반 결제";
  }

  /** 결제수단 라벨: "{카드사} {신용카드|계좌이체}". 카드사 미상이면 수단만. */
  private static String buildPaymentMethod(Payment p) {
    String suffix = p.getMethod() == PaymentMethod.TRANSFER ? "계좌이체" : "신용카드";
    String company = p.getCardCompany();
    if (company == null || company.isBlank()) return suffix;
    return company + " " + suffix;
  }

  private static String buildPaymentDay(Contract c) {
    if (c == null || c.getPaymentDay() == null) return null;
    return "매월 " + c.getPaymentDay() + "일";
  }

  /** 임차인 주소: 별칭이 있으면 "별칭 (전체주소)", 없으면 전체주소만. */
  private static String buildTenantAddress(Contract c) {
    if (c == null) return null;
    String base = c.getPropertyAddress();
    if (base == null) return null;
    String detail = c.getPropertyAddressDetail();
    String full = (detail == null || detail.isBlank()) ? base : base + " " + detail;
    String alias = c.getPropertyAddressAlias();
    if (alias == null || alias.isBlank()) return full;
    return alias + " (" + full + ")";
  }

  private static Long toLong(BigDecimal v) {
    return v != null ? v.longValue() : 0L;
  }

  private static String formatDateTime(LocalDateTime t) {
    return t != null ? t.format(DATETIME) : null;
  }

  /** figma 디자인 카드번호 포맷: "**** **** **** 1234". */
  private static String maskCardNumber(String stored) {
    if (stored == null || stored.isBlank()) return "**** **** **** ****";
    String digits = stored.replaceAll("[^0-9]", "");
    String last4 = digits.length() >= 4 ? digits.substring(digits.length() - 4) : digits;
    return "**** **** **** " + (last4.isEmpty() ? "****" : last4);
  }
}
