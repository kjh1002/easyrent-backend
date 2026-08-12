package com.easyrent.backend.domain.v1.home.repository;

import com.easyrent.backend.domain.v1.home.entity.BenefitEvent;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BenefitEventRepository extends JpaRepository<BenefitEvent, Long> {

  /** 활성화된 이벤트 목록 조회 (표시 순서대로) */
  List<BenefitEvent> findByIsActiveTrueOrderByDisplayOrderAsc();
}
