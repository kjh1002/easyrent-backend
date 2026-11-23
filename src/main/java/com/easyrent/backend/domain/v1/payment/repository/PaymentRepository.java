package com.easyrent.backend.domain.v1.payment.repository;

import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

  Optional<Payment> findByOrderId(String orderId);

  Optional<Payment> findByPgTransactionId(String pgTransactionId);

  Optional<Payment> findByIdAndUserId(Long id, Long userId);

  /** 완료된 결제 존재 여부 — 신규 가입 쿠폰 "첫 결제" 판정용 (취소된 결제는 제외). */
  boolean existsByUserIdAndStatus(Long userId, PaymentStatus status);

  /**
   * 주어진 contract id 리스트에 대해 (contractId, latestPaymentId) 쌍을 한 번에 조회. 각 contract 별로 가장 큰 payment id
   * 만 반환.
   */
  @Query(
      "SELECT p.contract.id, MAX(p.id) FROM Payment p "
          + "WHERE p.contract.id IN :contractIds "
          + "GROUP BY p.contract.id")
  List<Object[]> findLatestPaymentIdsByContractIds(@Param("contractIds") List<Long> contractIds);

  /** 송금 실패 후 사용자가 아직 취소(요청)하지 않은 결제 id — 계좌 수정보다 결제 취소가 먼저 필요한 건. */
  @Query(
      "SELECT MAX(p.id) FROM Payment p "
          + "WHERE p.contract.id = :contractId "
          + "AND p.transferFailedAt IS NOT NULL AND p.transferredAt IS NULL "
          + "AND p.cancelledAt IS NULL AND p.cancelRequestedAt IS NULL")
  Optional<Long> findUncancelledTransferFailedPaymentId(@Param("contractId") Long contractId);

  // 사용자 결제 내역 조회 — PENDING/FAILED 는 노출 제외 (결제창 중단 등은 사용자 입장에서 "시도 안 함").
  // 운영/감사용 조회는 findAllForAdmin 사용.
  @Query(
      "SELECT p FROM Payment p WHERE p.user.id = :userId "
          + "AND p.status IN ("
          + "  com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentStatus.COMPLETED,"
          + "  com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentStatus.CANCELED"
          + ") "
          + "AND (:startDate IS NULL OR DATE(p.createdAt) >= :startDate) "
          + "AND (:endDate IS NULL OR DATE(p.createdAt) <= :endDate) "
          + "AND (:status IS NULL OR p.status = :status)")
  Page<Payment> findByUserIdWithFilters(
      @Param("userId") Long userId,
      @Param("startDate") LocalDate startDate,
      @Param("endDate") LocalDate endDate,
      @Param("status") PaymentStatus status,
      Pageable pageable);

  List<Payment> findByUserIdAndStatus(Long userId, PaymentStatus status);

  @Query(
      "SELECT p FROM Payment p WHERE p.contract.id = :contractId "
          + "AND p.status = com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentStatus.COMPLETED "
          + "AND p.transferredAt IS NULL AND p.cancelledAt IS NULL")
  Optional<Payment> findActiveCycleByContractId(@Param("contractId") Long contractId);

  @Query(
      "SELECT p FROM Payment p WHERE (:status IS NULL OR p.status = :status) "
          + "AND (:method IS NULL OR p.method = :method) "
          + "AND (:startDate IS NULL OR DATE(p.createdAt) >= :startDate) "
          + "AND (:endDate IS NULL OR DATE(p.createdAt) <= :endDate) "
          + "AND (:search IS NULL OR p.user.name LIKE %:search% OR p.user.phone LIKE %:search%)")
  Page<Payment> findAllForAdmin(
      @Param("status") PaymentStatus status,
      @Param("method") Payment.PaymentMethod method,
      @Param("startDate") LocalDate startDate,
      @Param("endDate") LocalDate endDate,
      @Param("search") String search,
      Pageable pageable);

  @Query("SELECT COALESCE(SUM(p.finalAmount), 0) FROM Payment p WHERE p.status = :status")
  java.math.BigDecimal sumFinalAmountByStatus(@Param("status") PaymentStatus status);

  @Query(
      "SELECT COALESCE(SUM(p.finalAmount), 0) FROM Payment p WHERE p.status = :status "
          + "AND YEAR(p.createdAt) = :year AND MONTH(p.createdAt) = :month")
  java.math.BigDecimal sumFinalAmountByStatusAndMonth(
      @Param("status") PaymentStatus status, @Param("year") int year, @Param("month") int month);

  long countByStatus(PaymentStatus status);

  @Query(
      "SELECT COUNT(p) FROM Payment p WHERE p.status IN :statuses "
          + "AND YEAR(p.createdAt) = :year AND MONTH(p.createdAt) = :month")
  long countByStatusInAndMonth(
      @Param("statuses") java.util.List<PaymentStatus> statuses,
      @Param("year") int year,
      @Param("month") int month);

  List<Payment> findByContractId(Long contractId);
}
