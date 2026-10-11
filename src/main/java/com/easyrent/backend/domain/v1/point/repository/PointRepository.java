package com.easyrent.backend.domain.v1.point.repository;

import com.easyrent.backend.domain.v1.point.entity.Point;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PointRepository extends JpaRepository<Point, Long> {

  Page<Point> findByUser_IdOrderByCreatedAtDesc(Long userId, Pageable pageable);

  void deleteByUser_Id(Long userId);

  /** 특정 결제로 생긴 포인트 합계 (예: 결제 적립분) — 취소 시 실제 적립된 만큼 회수. */
  @Query(
      "SELECT COALESCE(SUM(p.amount), 0) FROM Point p WHERE p.relatedPaymentId = :paymentId"
          + " AND p.pointType = :type AND p.description = :description")
  int sumAmountByPayment(
      @Param("paymentId") Long paymentId,
      @Param("type") Point.PointType type,
      @Param("description") String description);
}
