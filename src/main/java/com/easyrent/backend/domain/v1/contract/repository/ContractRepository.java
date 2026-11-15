package com.easyrent.backend.domain.v1.contract.repository;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.contract.entity.Contract.PaymentType;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ReviewStage;
import jakarta.persistence.LockModeType;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContractRepository extends JpaRepository<Contract, Long> {

  Page<Contract> findByUserIdAndDeletedFalse(Long userId, Pageable pageable);

  @Query(
      "SELECT c FROM Contract c WHERE c.user.id = :userId AND c.deleted = false "
          + "AND (:status IS NULL OR c.status = :status)")
  Page<Contract> findByUserIdAndStatus(
      @Param("userId") Long userId, @Param("status") ContractStatus status, Pageable pageable);

  List<Contract> findByUserIdAndStatusAndDeletedFalse(Long userId, ContractStatus status);

  Optional<Contract> findByIdAndUserIdAndDeletedFalse(Long id, Long userId);

  Optional<Contract> findByIdAndDeletedFalse(Long id);

  @Lock(LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT c FROM Contract c WHERE c.id = :id AND c.deleted = false")
  Optional<Contract> findByIdForUpdate(@Param("id") Long id);

  @Query(
      "SELECT c FROM Contract c WHERE c.deleted = false "
          + "AND (:status IS NULL OR c.status = :status) "
          + "AND (:reviewStage IS NULL OR c.reviewStage = :reviewStage) "
          + "AND (:paymentType IS NULL OR c.paymentType = :paymentType) "
          + "AND (:search IS NULL OR c.user.name LIKE %:search% OR c.propertyAddress LIKE %:search%)")
  Page<Contract> findAllForAdmin(
      @Param("status") ContractStatus status,
      @Param("reviewStage") ReviewStage reviewStage,
      @Param("paymentType") PaymentType paymentType,
      @Param("search") String search,
      Pageable pageable);

  /** 관리자 수동 검수 대기열 — AI가 보류한 계약(reviewStage=AUTO_FAILED)을 오래된 순으로 조회. */
  @Query(
      "SELECT c FROM Contract c JOIN FETCH c.user u "
          + "WHERE c.deleted = false AND c.reviewStage = :stage "
          + "ORDER BY c.updatedAt ASC")
  Page<Contract> findPendingManualReview(@Param("stage") ReviewStage stage, Pageable pageable);

  long countByReviewStageAndDeletedFalse(ReviewStage reviewStage);

  long countByDeletedFalse();

  long countByStatusAndDeletedFalse(ContractStatus status);

  long countByStatusInAndDeletedFalse(Collection<ContractStatus> statuses);

  List<Contract> findByUserIdAndStatusInAndDeletedFalse(
      Long userId, Collection<ContractStatus> statuses);

  @Query(
      "SELECT COUNT(c) FROM Contract c WHERE c.deleted = false AND "
          + "YEAR(c.createdAt) = :year AND MONTH(c.createdAt) = :month")
  long countByCreatedAtMonth(@Param("year") int year, @Param("month") int month);

  /**
   * 다음 결제일이 특정 날짜인 특정 상태 계약 조회 (PaymentReminderScheduler용).
   *
   * <p>JOIN FETCH로 user를 한 번에 로드하여 N+1을 방지한다. 날짜 필터링도 DB에서 수행해 앱 메모리로 끌어올리지 않는다.
   *
   * @param targetDate 다음 결제일 (예: 오늘+3일, 오늘+1일)
   * @return 조건에 맞는 계약 목록 (user 즉시 로드 상태)
   */
  @Query(
      "SELECT c FROM Contract c JOIN FETCH c.user u "
          + "WHERE c.deleted = false "
          + "AND c.status = :status "
          + "AND c.nextPaymentDate = :targetDate")
  List<Contract> findByStatusAndNextPaymentDateWithUser(
      @Param("status") ContractStatus status, @Param("targetDate") LocalDate targetDate);

  /** 특정 상태이며 nextPaymentDate 가 주어진 날짜 이전(미포함)인 계약 조회 (PAID → REGISTERED 복귀용). */
  List<Contract> findByStatusAndNextPaymentDateBeforeAndDeletedFalse(
      ContractStatus status, LocalDate date);

  /** 특정 상태이며 nextPaymentDate 가 주어진 날짜 이하인 계약 조회 (SCHEDULED → TRANSFERRING 전이용). */
  List<Contract> findByStatusAndNextPaymentDateLessThanEqualAndDeletedFalse(
      ContractStatus status, LocalDate date);

  /**
   * 특정 상태이며 updatedAt 이 cutoff 이전인 계약을 일괄 소프트 삭제 (DRAFT 자동 정리용).
   *
   * @return 삭제 처리된 행 수
   */
  @Modifying
  @Query(
      "UPDATE Contract c SET c.deleted = true "
          + "WHERE c.status = :status AND c.updatedAt < :cutoff AND c.deleted = false")
  int softDeleteStaleByStatus(
      @Param("status") ContractStatus status, @Param("cutoff") LocalDateTime cutoff);

  /** 키 로테이션 대상(현재 키 버전이 아닌 임대인 계좌) 건수. keyVersion null 은 1 로 간주. */
  @Query(
      "SELECT COUNT(c) FROM Contract c WHERE c.deleted = false "
          + "AND c.landlordAccountNumber IS NOT NULL "
          + "AND COALESCE(c.keyVersion, 1) <> :keyVersion")
  long countByKeyVersionNot(@Param("keyVersion") int keyVersion);

  /** 키 로테이션 대상 계약을 id 커서 기준 오름차순으로 조회 (배치 재암호화용). */
  @Query(
      "SELECT c FROM Contract c WHERE c.deleted = false "
          + "AND c.landlordAccountNumber IS NOT NULL "
          + "AND COALESCE(c.keyVersion, 1) <> :keyVersion "
          + "AND c.id > :lastId ORDER BY c.id ASC")
  List<Contract> findForKeyRotation(
      @Param("keyVersion") int keyVersion, @Param("lastId") Long lastId, Pageable pageable);

  /**
   * 보존 기간이 끝난 분리 보관 계약: 회원이 탈퇴 후 복구 기간을 넘겼고, 계약과 그 결제 모두 cutoff(5년 전) 이후로 변동이 없는 것. 아직 파기하지 않은 것만.
   */
  @Query(
      "SELECT c FROM Contract c WHERE c.piiDestroyedAt IS NULL "
          + "AND c.user.deleted = true AND c.user.deletedAt < :recoveryCutoff "
          + "AND c.updatedAt < :cutoff "
          + "AND NOT EXISTS (SELECT 1 FROM Payment p WHERE p.contract = c AND p.updatedAt >= :cutoff)")
  List<Contract> findRetentionExpired(
      @Param("cutoff") LocalDateTime cutoff,
      @Param("recoveryCutoff") LocalDateTime recoveryCutoff,
      Pageable pageable);
}
