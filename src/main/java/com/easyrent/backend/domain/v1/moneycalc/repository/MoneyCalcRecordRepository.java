package com.easyrent.backend.domain.v1.moneycalc.repository;

import com.easyrent.backend.domain.v1.moneycalc.entity.MoneyCalcRecord;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MoneyCalcRecordRepository extends JpaRepository<MoneyCalcRecord, Long> {

  Optional<MoneyCalcRecord> findByUserIdAndYearMonth(Long userId, String yearMonth);

  /** 사용자의 모든 기록을 최신 월부터 */
  List<MoneyCalcRecord> findByUserIdOrderByYearMonthDesc(Long userId);
}
