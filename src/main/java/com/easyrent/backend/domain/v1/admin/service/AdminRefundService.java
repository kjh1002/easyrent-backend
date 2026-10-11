package com.easyrent.backend.domain.v1.admin.service;

import com.easyrent.backend.domain.v1.admin.dto.AdminRefundApproveRequest;
import com.easyrent.backend.domain.v1.admin.dto.AdminRefundRejectRequest;
import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.payment.client.DanalPaymentClient;
import com.easyrent.backend.domain.v1.payment.dto.pg.DanalCancelRequest;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentStatus;
import com.easyrent.backend.domain.v1.payment.entity.Refund;
import com.easyrent.backend.domain.v1.payment.entity.Refund.RefundStatus;
import com.easyrent.backend.domain.v1.payment.entity.Refund.RefundType;
import com.easyrent.backend.domain.v1.payment.repository.PaymentRepository;
import com.easyrent.backend.domain.v1.payment.repository.RefundRepository;
import com.easyrent.backend.domain.v1.payment.service.PaymentService;
import com.easyrent.backend.domain.v1.payment.service.TransferService;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import java.time.LocalDateTime;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminRefundService {

  // 다날 cancelType: C=전체, P=부분
  private static final String CANCEL_TYPE_FULL = "C";
  private static final String CANCEL_TYPE_PARTIAL = "P";

  private final RefundRepository refundRepository;
  private final AdminLogService adminLogService;
  private final PaymentRepository paymentRepository;
  private final DanalPaymentClient danalPaymentClient;
  private final TransferService transferService;
  private final PaymentService paymentService;

  public Page<Refund> getRefunds(RefundStatus status, int page, int size) {
    Pageable pageable = PageRequest.of(page, size);
    return refundRepository.findAllForAdmin(status, pageable);
  }

  @Transactional
  public Map<String, Object> approveRefund(Long refundId, AdminRefundApproveRequest request) {
    Refund refund =
        refundRepository
            .findById(refundId)
            .orElseThrow(() -> new CustomException(ErrorCode.REFUND_NOT_FOUND));

    if (refund.getStatus() != RefundStatus.REQUESTED
        && refund.getStatus() != RefundStatus.PROCESSING) {
      throw new CustomException(ErrorCode.RESOURCE_NOT_FOUND);
    }

    Payment payment = refund.getPayment();
    if (payment.getStatus() != PaymentStatus.COMPLETED) {
      throw new CustomException(ErrorCode.PAYMENT_NOT_CANCELABLE);
    }

    boolean fullRefund = refund.getRefundType() != RefundType.PARTIAL;
    // 전액 환불이면 빅스 예약이체부터 취소 — 사용자 취소와 같은 순서(빅스 → 다날). 실패 시 예외 전파로 아무것도 취소되지 않는다.
    boolean bigsCanceled = fullRefund && transferService.cancelReservedForPayment(payment);

    // 다날 서버 취소 — 실패 시 PG_CANCEL_FAILED 전파로 트랜잭션 롤백 (DB·PG 정합성 보장)
    String cancelType =
        refund.getRefundType() == RefundType.PARTIAL ? CANCEL_TYPE_PARTIAL : CANCEL_TYPE_FULL;
    try {
      danalPaymentClient.cancel(
          DanalCancelRequest.builder()
              .method(payment.getMethod() != null ? payment.getMethod().name() : "CARD")
              .transactionId(payment.getPgTransactionId())
              .amount(refund.getRefundAmount())
              .cancelType(cancelType)
              .cancelReason(refund.getRefundReason())
              .build(),
          payment.isPreSettlement());
    } catch (RuntimeException danalFailure) {
      // 빅스 예약은 이미 취소됐는데 다날이 실패 — 사용자 취소 경로와 같이 불일치 알림 후 롤백 (재승인 시 빅스는 멱등)
      if (bigsCanceled) {
        paymentService.notifyCancelMismatch(payment);
      }
      throw danalFailure;
    }

    LocalDateTime now = LocalDateTime.now();

    refund.setStatus(RefundStatus.COMPLETED);
    refund.setAdminMemo(request.getAdminMemo());
    refundRepository.save(refund);

    // 전액 환불만 결제를 취소 상태로 — 부분 환불은 결제(와 예약 송금)가 유지된다.
    if (fullRefund) {
      payment.setStatus(PaymentStatus.CANCELED);
      payment.setCancelledAt(now);
      paymentRepository.save(payment);
      // 계약을 결제 전 상태로 되돌려 재결제 가능하게 (사용자 취소와 동일)
      Contract contract = payment.getContract();
      if (contract != null && contract.getStatus() == ContractStatus.SCHEDULED) {
        contract.setStatus(ContractStatus.REGISTERED);
      }
      // 적립 회수·사용 포인트 복원·쿠폰 복원 (부분 환불은 혜택 배분 기준이 정해지지 않아 그대로 둔다)
      paymentService.revertBenefits(payment);
    }

    adminLogService.log(
        com.easyrent.backend.domain.v1.admin.entity.AdminLog.ActionType.REFUND_APPROVE,
        "REFUND",
        refundId,
        "환불 승인: " + refund.getRefundAmount() + "원",
        Map.of(
            "refundId",
            refundId,
            "paymentId",
            payment.getId(),
            "adminMemo",
            request.getAdminMemo() != null ? request.getAdminMemo() : ""));

    return Map.of(
        "message",
        "환불이 승인되었습니다.",
        "refundId",
        refundId,
        "paymentId",
        payment.getId(),
        "refundAmount",
        refund.getRefundAmount(),
        "status",
        "COMPLETED",
        "adminMemo",
        request.getAdminMemo() != null ? request.getAdminMemo() : "",
        "processedAt",
        now);
  }

  @Transactional
  public Map<String, Object> rejectRefund(Long refundId, AdminRefundRejectRequest request) {
    Refund refund =
        refundRepository
            .findById(refundId)
            .orElseThrow(() -> new CustomException(ErrorCode.REFUND_NOT_FOUND));

    if (refund.getStatus() != RefundStatus.REQUESTED
        && refund.getStatus() != RefundStatus.PROCESSING) {
      throw new CustomException(ErrorCode.RESOURCE_NOT_FOUND);
    }

    refund.setStatus(RefundStatus.REJECTED);
    refund.setAdminMemo(request.getAdminMemo());
    refundRepository.save(refund);

    adminLogService.log(
        com.easyrent.backend.domain.v1.admin.entity.AdminLog.ActionType.REFUND_REJECT,
        "REFUND",
        refundId,
        "환불 거부",
        Map.of(
            "refundId",
            refundId,
            "paymentId",
            refund.getPayment().getId(),
            "adminMemo",
            request.getAdminMemo() != null ? request.getAdminMemo() : ""));

    LocalDateTime now = LocalDateTime.now();
    return Map.of(
        "message",
        "환불이 거부되었습니다.",
        "refundId",
        refundId,
        "paymentId",
        refund.getPayment().getId(),
        "status",
        "REJECTED",
        "adminMemo",
        request.getAdminMemo() != null ? request.getAdminMemo() : "",
        "processedAt",
        now);
  }
}
