package com.easyrent.backend.domain.v1.home.repository;

import com.easyrent.backend.domain.v1.home.entity.HomeNotification;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface HomeNotificationRepository extends JpaRepository<HomeNotification, Long> {

  /** 활성화된 공지 목록 조회 (표시 순서대로) */
  List<HomeNotification> findByIsActiveTrueOrderByDisplayOrderAsc();
}
