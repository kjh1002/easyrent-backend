package com.easyrent.backend.domain.v1.lottorent.repository;

import com.easyrent.backend.domain.v1.lottorent.entity.LottoRound;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LottoRoundRepository extends JpaRepository<LottoRound, Long> {

  /** 특정 사용자의 특정 날짜(generatedAt 기준) 회차를 시간 오름차순으로 조회. */
  @Query(
      "select r from LottoRound r "
          + "where r.user.id = :userId "
          + "and r.generatedAt >= :startInclusive "
          + "and r.generatedAt < :endExclusive "
          + "order by r.generatedAt asc")
  List<LottoRound> findByUserAndDateRange(
      Long userId, LocalDateTime startInclusive, LocalDateTime endExclusive);

  /** 저장(liked=true)된 줄을 하나라도 가진 사용자의 회차를 최신순으로. */
  @Query(
      "select distinct r from LottoRound r join r.lines l "
          + "where r.user.id = :userId and l.liked = true "
          + "order by r.generatedAt desc")
  List<LottoRound> findSavedByUser(Long userId);

  /** 사용자의 날짜별 생성 횟수 (이전 추천 기록 목록용). 최신 날짜순. */
  @Query(
      "select cast(r.generatedAt as localdate) as date, count(r) as cnt "
          + "from LottoRound r "
          + "where r.user.id = :userId "
          + "group by cast(r.generatedAt as localdate) "
          + "order by cast(r.generatedAt as localdate) desc")
  List<Object[]> findDateSummariesByUser(Long userId);
}
