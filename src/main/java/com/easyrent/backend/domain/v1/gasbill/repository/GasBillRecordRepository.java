package com.easyrent.backend.domain.v1.gasbill.repository;

import com.easyrent.backend.domain.v1.gasbill.entity.GasBillRecord;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface GasBillRecordRepository extends JpaRepository<GasBillRecord, Long> {

  /** 사용자의 가장 최근 record (BannerGasBill / GraphGasBill 용) */
  Optional<GasBillRecord> findFirstByUserIdOrderByRecordedAtDesc(Long userId);

  /** 사용자의 특정 날짜(00:00 ~ 다음 날 00:00) 범위 안에 있는 가장 최신 record. upsert 키로 사용. */
  Optional<GasBillRecord> findFirstByUserIdAndRecordedAtBetweenOrderByRecordedAtDesc(
      Long userId, LocalDateTime startInclusive, LocalDateTime endExclusive);

  /**
   * 사용자의 record 를 예측 대상 월(predicted_month)별로 그룹핑하여 각 월의 최신 1건만 최신순으로 반환. HistoryGasBill 카드: 1 카드 =
   * 1 예측 대상 월. 같은 월에 여러 번 입력했다면 가장 최근 입력만 노출.
   */
  @Query(
      value =
          "SELECT * FROM gas_bill_record "
              + "WHERE id IN ("
              + "  SELECT MAX(id) FROM gas_bill_record "
              + "  WHERE user_id = :userId "
              + "  GROUP BY predicted_month"
              + ") "
              + "ORDER BY predicted_month DESC",
      nativeQuery = true)
  List<GasBillRecord> findLatestPerPredictedMonthByUserId(@Param("userId") Long userId);

  /** 소유 검증 포함 단건 조회 (삭제 시) */
  Optional<GasBillRecord> findByIdAndUserId(Long id, Long userId);
}
