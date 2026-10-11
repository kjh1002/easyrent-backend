package com.easyrent.backend.domain.v1.coupon.repository;

import com.easyrent.backend.domain.v1.coupon.entity.UserCoupon;
import com.easyrent.backend.domain.v1.coupon.entity.UserCoupon.UserCouponStatus;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserCouponRepository extends JpaRepository<UserCoupon, Long> {

  List<UserCoupon> findByUserId(Long userId);

  @Query(
      "SELECT uc FROM UserCoupon uc WHERE uc.user.id = :userId "
          + "AND (:status IS NULL OR uc.status = :status)")
  List<UserCoupon> findByUserIdAndStatus(
      @Param("userId") Long userId, @Param("status") UserCouponStatus status);

  /** 사용(USED) 또는 만료(ISSUED + validUntil 과거)된 쿠폰 중 최근 withinDays 이내만 조회 */
  @Query(
      "SELECT uc FROM UserCoupon uc WHERE uc.user.id = :userId "
          + "AND ("
          + " (uc.status = :usedStatus AND uc.usedAt >= :since)"
          + " OR (uc.status = :issuedStatus AND COALESCE(uc.validUntil, uc.coupon.validUntil) IS NOT NULL "
          + "     AND COALESCE(uc.validUntil, uc.coupon.validUntil) < :now "
          + "     AND COALESCE(uc.validUntil, uc.coupon.validUntil) >= :since)"
          + ") ORDER BY COALESCE(uc.usedAt, uc.validUntil, uc.coupon.validUntil) DESC")
  List<UserCoupon> findUsedOrExpiredSince(
      @Param("userId") Long userId,
      @Param("since") LocalDateTime since,
      @Param("now") LocalDateTime now,
      @Param("usedStatus") UserCouponStatus usedStatus,
      @Param("issuedStatus") UserCouponStatus issuedStatus);

  Optional<UserCoupon> findByIdAndUserId(Long id, Long userId);

  boolean existsByUserIdAndCouponId(Long userId, Long couponId);

  boolean existsByUserIdAndCouponIdAndStatus(Long userId, Long couponId, UserCouponStatus status);

  Optional<UserCoupon> findFirstByUserIdAndCouponIdAndStatus(
      Long userId, Long couponId, UserCouponStatus status);

  Optional<UserCoupon> findByPayment_Id(Long paymentId);

  /**
   * 만료 임박(범위 내) ISSUED 상태의 UserCoupon을 user/coupon과 함께 한 번에 조회.
   *
   * <p>N+1 방지를 위해 JOIN FETCH로 user, coupon을 즉시 로드. UserCoupon.validUntil이 비어있는 경우
   * Coupon.validUntil로 폴백.
   */
  @Query(
      "SELECT uc FROM UserCoupon uc "
          + "JOIN FETCH uc.user u "
          + "JOIN FETCH uc.coupon c "
          + "WHERE uc.status = com.easyrent.backend.domain.v1.coupon.entity.UserCoupon.UserCouponStatus.ISSUED "
          + "AND c.isActive = TRUE "
          + "AND COALESCE(uc.validUntil, c.validUntil) BETWEEN :start AND :end")
  List<UserCoupon> findExpiringIssuedWithUserAndCoupon(
      @Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

  long countByUserIdAndStatus(Long userId, UserCouponStatus status);

  void deleteByUser_Id(Long userId);

  /** 유효기간 없는 쿠폰(신규 가입·초대)으로 바뀐 뒤에도 과거 발급분에 남은 개별 만료일 해제. */
  @org.springframework.transaction.annotation.Transactional
  @org.springframework.data.jpa.repository.Modifying
  @org.springframework.data.jpa.repository.Query(
      "UPDATE UserCoupon uc SET uc.validUntil = null "
          + "WHERE uc.validUntil IS NOT NULL AND uc.coupon.couponCode IN :codes")
  int clearValidUntilForCoupons(
      @org.springframework.data.repository.query.Param("codes") java.util.Collection<String> codes);
}
