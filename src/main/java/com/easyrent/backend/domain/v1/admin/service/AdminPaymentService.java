package com.easyrent.backend.domain.v1.admin.service;

import com.easyrent.backend.domain.v1.admin.entity.AdminLog;
import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.notification.alimtalk.AlimTalkService;
import com.easyrent.backend.domain.v1.notification.entity.Notification.NotificationType;
import com.easyrent.backend.domain.v1.notification.service.NotificationService;
import com.easyrent.backend.domain.v1.payment.dto.bigs.BigsTransferItem;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentMethod;
import com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentStatus;
import com.easyrent.backend.domain.v1.payment.repository.PaymentRepository;
import com.easyrent.backend.domain.v1.payment.service.PaymentService;
import com.easyrent.backend.domain.v1.payment.service.ReferralRewardService;
import com.easyrent.backend.domain.v1.payment.service.TransferService;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.util.OciUtil;
import com.easyrent.backend.global.util.OciUtil.PresignedUploadResult;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminPaymentService {

  /** 이체확인증 열람 서명 URL 만료(초). 계약서 미리보기와 동일하게 단기(5분)로만 노출 — PII 보호. */
  private static final long RECEIPT_URL_EXPIRY_SECONDS = 300; // 5분

  private final PaymentRepository paymentRepository;
  private final AdminLogService adminLogService;
  private final OciUtil ociUtil;
  private final TransferService transferService;
  private final ReferralRewardService referralRewardService;
  private final AlimTalkService alimTalkService;
  private final NotificationService notificationService;
  private final PaymentService paymentService;

  public Page<Payment> getPayments(
      PaymentStatus status,
      PaymentMethod method,
      LocalDate startDate,
      LocalDate endDate,
      String search,
      int page,
      int size) {
    String searchParam = (search != null && !search.isBlank()) ? search : null;
    Pageable pageable = PageRequest.of(page, size);
    return paymentRepository.findAllForAdmin(
        status, method, startDate, endDate, searchParam, pageable);
  }

  public Map<String, Object> getPaymentsWithSummary(
      PaymentStatus status,
      PaymentMethod method,
      LocalDate startDate,
      LocalDate endDate,
      String search,
      int page,
      int size) {
    Page<Payment> paymentPage = getPayments(status, method, startDate, endDate, search, page, size);

    List<Map<String, Object>> payments =
        paymentPage.getContent().stream()
            .map(
                p -> {
                  Map<String, Object> map = new HashMap<>();
                  map.put("id", p.getId());
                  map.put("userId", p.getUser().getId());
                  map.put("userName", p.getUser().getName());
                  map.put("userEmail", p.getUser().getEmail());
                  map.put("userPhone", formatPhone(p.getUser().getPhone()));
                  map.put("contractId", p.getContract().getId());
                  map.put("orderId", p.getOrderId());
                  map.put("orderName", p.getOrderName());
                  map.put("finalAmount", p.getFinalAmount().longValue());
                  map.put("method", p.getMethod().name());
                  map.put("cardCompany", p.getCardCompany());
                  map.put("cardNumber", p.getCardNumber());
                  map.put("pgTransactionId", p.getPgTransactionId());
                  map.put("receiptUrl", p.getReceiptUrl());
                  map.put("installmentMonths", p.getInstallmentMonths());
                  map.put(
                      "baseAmount",
                      p.getBaseAmount() != null ? p.getBaseAmount().longValue() : null);
                  map.put(
                      "couponDiscount",
                      p.getCouponDiscount() != null ? p.getCouponDiscount().longValue() : 0L);
                  map.put(
                      "pointDiscount",
                      p.getPointDiscount() != null ? p.getPointDiscount().longValue() : 0L);
                  map.put("fee", p.getFee() != null ? p.getFee().longValue() : 0L);
                  map.put("status", p.getStatus().name());
                  map.put("approvedAt", p.getApprovedAt());
                  map.put("createdAt", p.getCreatedAt());
                  // 빅스페이먼츠 이체확인증 증빙 상태 — 프론트 상태 표시용.
                  map.put("hasReceipt", p.getTransferReceiptUrl() != null);
                  map.put("bigsPaymentCode", p.getBigsPaymentCode());
                  map.put("receiptUploadedAt", p.getReceiptUploadedAt());
                  return map;
                })
            .collect(Collectors.toList());

    long totalRevenue =
        paymentRepository.sumFinalAmountByStatus(PaymentStatus.COMPLETED).longValue();
    long completedCount = paymentRepository.countByStatus(PaymentStatus.COMPLETED);
    long failedCount = paymentRepository.countByStatus(PaymentStatus.FAILED);
    long canceledCount = paymentRepository.countByStatus(PaymentStatus.CANCELED);

    Map<String, Object> summary = new HashMap<>();
    summary.put("totalRevenue", totalRevenue);
    summary.put("completedCount", completedCount);
    summary.put("failedCount", failedCount);
    summary.put("canceledCount", canceledCount);
    // legacy 호환 — 어드민 SPA 가 refundedCount 키도 같이 보고 있으니 함께 노출.
    summary.put("refundedCount", canceledCount);

    Map<String, Object> result = new HashMap<>();
    result.put("payments", payments);
    result.put("totalPages", paymentPage.getTotalPages());
    result.put("totalElements", paymentPage.getTotalElements());
    result.put("currentPage", paymentPage.getNumber());
    result.put("summary", summary);
    return result;
  }

  /**
   * 관리자 송금 완료 처리. TRANSFERRING 상태의 계약에 대해 활성 사이클(Payment.transferredAt/cancelledAt 둘 다 NULL)을 송금
   * 완료로 마킹하고, 계약 상태를 PAID 로 전이한 뒤 사용자에게 송금완료 알림톡(C1)을 보낸다. 두 전이는 한 트랜잭션으로 묶여 부분 적용을 방지한다.
   */
  @Transactional
  public Map<String, Object> completeTransfer(Long paymentId) {
    return completeTransfer(paymentId, null, null);
  }

  /**
   * 송금 완료 처리 + 선택적 증빙(이체확인증/결제코드) 첨부. transferReceiptUrl/bigsPaymentCode 는 둘 다 선택 — null 이면 기존
   * 동작(증빙 없이 마킹)과 동일하며, 값이 있으면 함께 저장한다(receiptUploadedAt 갱신).
   */
  @Transactional
  public Map<String, Object> completeTransfer(
      Long paymentId, String transferReceiptUrl, String bigsPaymentCode) {
    Payment payment =
        paymentRepository
            .findById(paymentId)
            .orElseThrow(() -> new CustomException(ErrorCode.PAYMENT_NOT_FOUND));

    Contract contract = payment.getContract();
    if (payment.getStatus() != PaymentStatus.COMPLETED
        || payment.getTransferredAt() != null
        || payment.getCancelledAt() != null
        || payment.isCancelPending()
        || (contract.getStatus() != ContractStatus.SCHEDULED
            && contract.getStatus() != ContractStatus.TRANSFERRING)) {
      throw new CustomException(ErrorCode.PAYMENT_NOT_TRANSFERABLE);
    }

    LocalDateTime now = LocalDateTime.now();
    payment.setTransferredAt(now);
    // 선택 증빙 — 있으면 함께 저장(둘 다 null 이면 no-op, 기존 동작 유지).
    payment.attachTransferReceipt(transferReceiptUrl, bigsPaymentCode);
    paymentRepository.save(payment);

    contract.setStatus(ContractStatus.PAID);
    // [혜택 종료 2026-10] 친구 초대 보상 지급 중단
    // referralRewardService.grantOnFirstTransfer(payment);
    alimTalkService.sendTransferComplete(payment);

    adminLogService.log(
        AdminLog.ActionType.PAYMENT_TRANSFER_COMPLETE,
        "PAYMENT",
        paymentId,
        "송금 완료 처리: " + payment.getOrderId(),
        Map.of(
            "paymentId",
            paymentId,
            "contractId",
            contract.getId(),
            "hasReceipt",
            payment.getTransferReceiptUrl() != null));

    Map<String, Object> result = new HashMap<>();
    result.put("message", "송금 완료 처리되었습니다.");
    result.put("paymentId", paymentId);
    result.put("contractId", contract.getId());
    result.put("contractStatus", ContractStatus.PAID.name());
    result.put("transferredAt", now);
    result.put("hasReceipt", payment.getTransferReceiptUrl() != null);
    result.put("bigsPaymentCode", payment.getBigsPaymentCode());
    result.put("receiptUploadedAt", payment.getReceiptUploadedAt());
    return result;
  }

  /**
   * 송금 실패 처리 — 계좌 오류 등으로 임대인에게 보내지 못한 결제를 실패로 표시한다. 결제(PG)는 취소하지 않는다(환불은 별도 정책). 사용자에게는 송금 실패만
   * 안내하고, 계약은 임대인 계좌를 수정하기 전까지 결제를 막는다.
   */
  @Transactional
  public Map<String, Object> failTransfer(Long paymentId, String reason) {
    Payment payment =
        paymentRepository
            .findById(paymentId)
            .orElseThrow(() -> new CustomException(ErrorCode.PAYMENT_NOT_FOUND));
    Contract contract = payment.getContract();
    if (payment.getStatus() != PaymentStatus.COMPLETED
        || payment.getTransferredAt() != null
        || payment.getCancelledAt() != null
        || payment.isCancelPending()
        || (contract.getStatus() != ContractStatus.SCHEDULED
            && contract.getStatus() != ContractStatus.TRANSFERRING)) {
      throw new CustomException(ErrorCode.PAYMENT_NOT_TRANSFERABLE);
    }

    transferService.failGeneralForPayment(paymentId, reason);
    transferService.cancelReservedForPayment(payment);

    LocalDateTime now = LocalDateTime.now();
    payment.setTransferFailedAt(now);
    payment.setTransferFailReason(reason);
    paymentRepository.save(payment);
    contract.setStatus(ContractStatus.REGISTERED);
    contract.setPayoutFixRequired(true);

    alimTalkService.sendTransferFailed(payment);
    notificationService.createAndSendNotification(
        payment.getUser(),
        NotificationType.PAYMENT_CHANGE,
        "임대인 송금에 실패했어요",
        "입력하신 임대인 계좌로 송금하지 못했어요. 결제 취소 후 계좌 정보를 수정해 주세요.",
        contract.getId(),
        "CONTRACT");

    adminLogService.log(
        AdminLog.ActionType.PAYMENT_TRANSFER_FAIL,
        "PAYMENT",
        paymentId,
        "송금 실패 처리: " + payment.getOrderId(),
        Map.of("paymentId", paymentId, "contractId", contract.getId(), "reason", reason));

    Map<String, Object> result = new HashMap<>();
    result.put("message", "송금 실패 처리되었습니다. 사용자에게 계좌 확인을 안내했습니다.");
    result.put("paymentId", paymentId);
    result.put("transferFailedAt", now);
    return result;
  }

  /**
   * 빅스페이먼츠 이체 등록(지급대행 API). 기존 수동 플로우(빅스 콘솔 이체 → transfer-complete)를 대체하는 자동 경로 — 등록만 하고 송금완료 전이는
   * 결과 웹훅이 수행한다. 상태 가드/중복 방지는 TransferService 가 담당한다.
   */
  @Transactional
  public Map<String, Object> buildTransferSheet(
      List<Long> paymentIds, String adminName, String ipAddress, String userAgent) {
    List<BigsTransferItem> items = transferService.buildManualTransferItems(paymentIds);
    paymentIds.stream()
        .distinct()
        .forEach(
            id ->
                adminLogService.logPiiAccess(
                    AdminLog.PiiTargetType.LANDLORD_ACCOUNT,
                    "T" + String.format("%010d", id),
                    List.of("landlordAccountNumber", "transferSheet"),
                    adminName,
                    ipAddress,
                    userAgent));
    return Map.of("items", items);
  }

  @Transactional
  public Map<String, Object> registerTransfer(Long paymentId, String operator) {
    Map<String, Object> result = transferService.registerForPayment(paymentId, operator);
    adminLogService.log(
        AdminLog.ActionType.PAYMENT_TRANSFER_REGISTER,
        "PAYMENT",
        paymentId,
        "빅스 이체 등록: requestId=" + result.get("bigsRequestId"),
        Map.of(
            "paymentId",
            paymentId,
            "bigsRequestId",
            String.valueOf(result.get("bigsRequestId")),
            "operator",
            operator == null || operator.isBlank() ? "기본" : operator.trim()));
    return result;
  }

  @Transactional
  public Map<String, Object> releaseTransfer(Long paymentId) {
    int released = transferService.releaseForPayment(paymentId);
    adminLogService.log(
        AdminLog.ActionType.PAYMENT_TRANSFER_RELEASE,
        "PAYMENT",
        paymentId,
        "빅스 이체 등록 해제: " + released + "건",
        Map.of("paymentId", paymentId, "released", released));
    return Map.of("released", released);
  }

  public Map<String, Object> transferOperators() {
    return Map.of(
        "enabled", transferService.isEnabled(), "operators", transferService.operatorNames());
  }

  /**
   * 이체확인증 업로드용 단기 Presigned URL(PAR) 발급. 계약서 업로드와 동일 패턴 — 프론트가 uploadUrl 로 파일을 직접 PUT 하고, fileUrl 을
   * 이후 transfer-complete/receipt 에 전달해 저장한다.
   */
  public Map<String, Object> getReceiptUploadUrl(Long paymentId, String fileName) {
    Payment payment =
        paymentRepository
            .findById(paymentId)
            .orElseThrow(() -> new CustomException(ErrorCode.PAYMENT_NOT_FOUND));

    PresignedUploadResult result = ociUtil.createReceiptUploadUrl(payment.getId(), fileName);

    Map<String, Object> body = new HashMap<>();
    body.put("uploadUrl", result.uploadUrl());
    body.put("fileUrl", result.fileUrl());
    body.put("objectName", result.objectName());
    body.put("expiresAt", result.expiresAt());
    return body;
  }

  /** 이미 송금완료된 결제에 이체확인증/결제코드를 나중에 첨부(또는 교체). 최소 하나는 있어야 하며, 저장 시 receiptUploadedAt 을 갱신한다. */
  @Transactional
  public Map<String, Object> attachReceipt(
      Long paymentId, String transferReceiptUrl, String bigsPaymentCode) {
    boolean hasUrl = transferReceiptUrl != null && !transferReceiptUrl.isBlank();
    boolean hasCode = bigsPaymentCode != null && !bigsPaymentCode.isBlank();
    if (!hasUrl && !hasCode) {
      throw new CustomException(ErrorCode.INVALID_INPUT);
    }

    Payment payment =
        paymentRepository
            .findById(paymentId)
            .orElseThrow(() -> new CustomException(ErrorCode.PAYMENT_NOT_FOUND));

    payment.attachTransferReceipt(transferReceiptUrl, bigsPaymentCode);
    paymentRepository.save(payment);

    adminLogService.log(
        AdminLog.ActionType.PAYMENT_RECEIPT_ATTACH,
        "PAYMENT",
        paymentId,
        "이체확인증/결제코드 첨부: " + payment.getOrderId(),
        Map.of("paymentId", paymentId, "hasReceipt", payment.getTransferReceiptUrl() != null));

    Map<String, Object> result = new HashMap<>();
    result.put("message", "이체확인증이 첨부되었습니다.");
    result.put("paymentId", paymentId);
    result.put("hasReceipt", payment.getTransferReceiptUrl() != null);
    result.put("bigsPaymentCode", payment.getBigsPaymentCode());
    result.put("receiptUploadedAt", payment.getReceiptUploadedAt());
    return result;
  }

  /**
   * 이체확인증 열람용 단기 서명 URL 발급 + 열람 감사 로그. 계약서 파일 열람 패턴 그대로 — 저장된 object URL 로 만료형 읽기 PAR 을 발급하고 누가 어떤
   * 이체확인증을 열람했는지 AdminLog 에 남긴다.
   */
  @Transactional
  public Map<String, Object> getReceiptUrl(Long paymentId) {
    Payment payment =
        paymentRepository
            .findById(paymentId)
            .orElseThrow(() -> new CustomException(ErrorCode.PAYMENT_NOT_FOUND));

    String fileUrl = payment.getTransferReceiptUrl();
    if (fileUrl == null || fileUrl.isBlank()) {
      throw new CustomException(ErrorCode.RESOURCE_NOT_FOUND);
    }

    String url = ociUtil.createContractReadUrl(fileUrl, RECEIPT_URL_EXPIRY_SECONDS);

    adminLogService.log(
        AdminLog.ActionType.PAYMENT_RECEIPT_VIEW,
        "PAYMENT",
        paymentId,
        "이체확인증 열람: " + payment.getOrderId(),
        Map.of("paymentId", paymentId));

    Map<String, Object> result = new HashMap<>();
    result.put("url", url);
    result.put("available", url != null);
    result.put("expiresInSeconds", RECEIPT_URL_EXPIRY_SECONDS);
    result.put("bigsPaymentCode", payment.getBigsPaymentCode());
    return result;
  }

  private String formatPhone(String phone) {
    if (phone == null || phone.length() < 8) {
      return phone;
    }
    if (phone.contains("-")) {
      return phone;
    }
    return phone.substring(0, 3) + "-" + phone.substring(3, 7) + "-" + phone.substring(7);
  }
}
