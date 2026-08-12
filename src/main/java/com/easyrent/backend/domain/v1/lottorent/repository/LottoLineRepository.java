package com.easyrent.backend.domain.v1.lottorent.repository;

import com.easyrent.backend.domain.v1.lottorent.entity.LottoLine;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface LottoLineRepository extends JpaRepository<LottoLine, Long> {

  /** 사용자 소유 검증 포함 - 다른 사용자의 줄을 토글하지 못하도록. */
  @Query("select l from LottoLine l " + "where l.id in :lineIds and l.round.user.id = :userId")
  List<LottoLine> findAllByIdsForUser(List<Long> lineIds, Long userId);
}
