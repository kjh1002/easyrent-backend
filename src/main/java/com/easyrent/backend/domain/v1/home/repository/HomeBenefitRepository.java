package com.easyrent.backend.domain.v1.home.repository;

import com.easyrent.backend.domain.v1.home.entity.HomeBenefit;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface HomeBenefitRepository extends JpaRepository<HomeBenefit, Long> {

  /** 활성화된 혜택 목록 조회 (표시 순서대로) */
  List<HomeBenefit> findByIsActiveTrueOrderByDisplayOrderAsc();

  /** [혜택 종료 2026-10] 운영 DB 에 남은 특정 혜택 카드를 노출에서 내린다. 행은 보존. */
  @org.springframework.transaction.annotation.Transactional
  @org.springframework.data.jpa.repository.Modifying
  @org.springframework.data.jpa.repository.Query(
      "UPDATE HomeBenefit h SET h.isActive = false WHERE h.isActive = true AND h.title = :title")
  int deactivateByTitle(@org.springframework.data.repository.query.Param("title") String title);
}
