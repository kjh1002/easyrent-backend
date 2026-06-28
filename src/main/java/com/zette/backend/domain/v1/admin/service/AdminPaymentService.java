package com.zette.backend.domain.v1.admin.service;

import com.zette.backend.domain.v1.admin.entity.AdminLog;
import com.zette.backend.domain.v1.contract.entity.Contract;
import com.zette.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.zette.backend.domain.v1.payment.entity.Payment;
import com.zette.backend.domain.v1.payment.entity.Payment.PaymentMethod;
import com.zette.backend.domain.v1.payment.entity.Payment.PaymentStatus;
import com.zette.backend.domain.v1.payment.repository.PaymentRepository;
import com.zette.backend.global.exception.CustomException;
import com.zette.backend.global.exception.ErrorCode;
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

  private final PaymentRepository paymentRepository;
  private final AdminLogService adminLogService;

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
   * 완료로 마킹하고, 계약 상태를 PAID 로 전이한다. 이 두 전이는 한 트랜잭션으로 묶여 부분 적용을 방지한다.
   */
  @Transactional
  public Map<String, Object> completeTransfer(Long paymentId) {
    Payment payment =
        paymentRepository
            .findById(paymentId)
            .orElseThrow(() -> new CustomException(ErrorCode.PAYMENT_NOT_FOUND));

    Contract contract = payment.getContract();
    if (payment.getStatus() != PaymentStatus.COMPLETED
        || payment.getTransferredAt() != null
        || payment.getCancelledAt() != null
        || contract.getStatus() != ContractStatus.TRANSFERRING) {
      throw new CustomException(ErrorCode.PAYMENT_NOT_TRANSFERABLE);
    }

    LocalDateTime now = LocalDateTime.now();
    payment.setTransferredAt(now);
    paymentRepository.save(payment);

    contract.setStatus(ContractStatus.PAID);

    adminLogService.log(
        AdminLog.ActionType.PAYMENT_TRANSFER_COMPLETE,
        "PAYMENT",
        paymentId,
        "송금 완료 처리: " + payment.getOrderId(),
        Map.of("paymentId", paymentId, "contractId", contract.getId()));

    return Map.of(
        "message",
        "송금 완료 처리되었습니다.",
        "paymentId",
        paymentId,
        "contractId",
        contract.getId(),
        "contractStatus",
        ContractStatus.PAID.name(),
        "transferredAt",
        now);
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
