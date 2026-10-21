package com.easyrent.backend.domain.v1.home.repository;

import com.easyrent.backend.domain.v1.home.entity.BenefitEvent;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BenefitEventRepository extends JpaRepository<BenefitEvent, Long> {

  /** 활성화된 이벤트 목록 조회 (표시 순서대로) */
  List<BenefitEvent> findByIsActiveTrueOrderByDisplayOrderAsc();

  /** [혜택 종료 2026-10] 운영 DB 에 남은 이벤트 카드(친구 초대·첫 결제 쿠폰)를 노출에서 내린다. 행은 보존. */
  @org.springframework.transaction.annotation.Transactional
  @org.springframework.data.jpa.repository.Modifying
  @org.springframework.data.jpa.repository.Query(
      "UPDATE BenefitEvent b SET b.isActive = false WHERE b.isActive = true")
  int deactivateAll();
}
