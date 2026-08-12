package com.easyrent.backend.domain.v1.coupon.repository;

import com.easyrent.backend.domain.v1.coupon.entity.Coupon;
import com.easyrent.backend.domain.v1.coupon.entity.Coupon.DiscountType;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CouponRepository extends JpaRepository<Coupon, Long> {

  Optional<Coupon> findByCouponCode(String couponCode);

  boolean existsByCouponCode(String couponCode);

  @Query(
      "SELECT c FROM Coupon c WHERE (:isActive IS NULL OR c.isActive = :isActive) "
          + "AND (:discountType IS NULL OR c.discountType = :discountType)")
  Page<Coupon> findAllForAdmin(
      @Param("isActive") Boolean isActive,
      @Param("discountType") DiscountType discountType,
      Pageable pageable);

  /** 특정 기간 내 만료되는 활성 쿠폰 조회 */
  List<Coupon> findByValidUntilBetweenAndIsActiveTrue(LocalDateTime start, LocalDateTime end);
}
