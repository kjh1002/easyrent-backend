package com.easyrent.backend.domain.v1.contract.repository;

import com.easyrent.backend.domain.v1.contract.entity.ContractDraft;
import java.time.LocalDateTime;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContractDraftRepository extends JpaRepository<ContractDraft, Long> {

  /**
   * 사용자의 작성 중인 계약 Draft 조회
   *
   * @param userId 사용자 ID
   * @return 작성 중인 Draft (없으면 empty)
   */
  Optional<ContractDraft> findByUserId(Long userId);

  /**
   * 사용자의 Draft 삭제
   *
   * @param userId 사용자 ID
   */
  void deleteByUserId(Long userId);

  /**
   * updatedAt 이 cutoff 이전인 Draft 일괄 삭제 (자동 정리용).
   *
   * @return 삭제된 행 수
   */
  @Modifying
  @Query("DELETE FROM ContractDraft d WHERE d.updatedAt < :cutoff")
  int deleteByUpdatedAtBefore(@Param("cutoff") LocalDateTime cutoff);
}
