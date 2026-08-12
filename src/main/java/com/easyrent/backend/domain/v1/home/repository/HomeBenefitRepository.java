package com.easyrent.backend.domain.v1.home.repository;

import com.easyrent.backend.domain.v1.home.entity.HomeBenefit;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface HomeBenefitRepository extends JpaRepository<HomeBenefit, Long> {

  /** 활성화된 혜택 목록 조회 (표시 순서대로) */
  List<HomeBenefit> findByIsActiveTrueOrderByDisplayOrderAsc();
}
