package com.easyrent.backend.domain.v1.payment.repository;

import com.easyrent.backend.domain.v1.payment.entity.Refund;
import com.easyrent.backend.domain.v1.payment.entity.Refund.RefundStatus;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface RefundRepository extends JpaRepository<Refund, Long> {

  @Query("SELECT r FROM Refund r WHERE (:status IS NULL OR r.status = :status)")
  Page<Refund> findAllForAdmin(@Param("status") RefundStatus status, Pageable pageable);

  List<Refund> findByUser_IdAndStatusIn(Long userId, List<RefundStatus> statuses);
}
