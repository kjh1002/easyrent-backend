package com.easyrent.backend.domain.v1.point.repository;

import com.easyrent.backend.domain.v1.point.entity.Point;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PointRepository extends JpaRepository<Point, Long> {

  Page<Point> findByUser_IdOrderByCreatedAtDesc(Long userId, Pageable pageable);

  void deleteByUser_Id(Long userId);
}
