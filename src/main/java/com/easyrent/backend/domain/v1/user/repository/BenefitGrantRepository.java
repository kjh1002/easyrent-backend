package com.easyrent.backend.domain.v1.user.repository;

import com.easyrent.backend.domain.v1.user.entity.BenefitGrant;
import com.easyrent.backend.domain.v1.user.entity.BenefitGrant.BenefitType;
import java.time.LocalDateTime;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BenefitGrantRepository extends JpaRepository<BenefitGrant, Long> {

  boolean existsByPhoneHmacAndBenefitType(String phoneHmac, BenefitType benefitType);

  /** 보관기간(1년) 지난 지급 이력 파기. */
  @Modifying
  @Query("DELETE FROM BenefitGrant g WHERE g.grantedAt < :cutoff")
  int deleteGrantedBefore(@Param("cutoff") LocalDateTime cutoff);
}
