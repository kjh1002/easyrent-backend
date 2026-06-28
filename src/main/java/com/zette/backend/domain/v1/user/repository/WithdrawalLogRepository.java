package com.zette.backend.domain.v1.user.repository;

import com.zette.backend.domain.v1.user.entity.WithdrawalLog;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WithdrawalLogRepository extends JpaRepository<WithdrawalLog, Long> {

  @Query(
      "SELECT wl FROM WithdrawalLog wl WHERE wl.phone = :phone "
          + "AND wl.user.deleted = true ORDER BY wl.createdAt DESC")
  Optional<WithdrawalLog> findLatestByPhone(@Param("phone") String phone);

  Optional<WithdrawalLog> findFirstByUser_IdOrderByCreatedAtDesc(Long userId);

  /** 재가입 검출: 과거 탈퇴 이력에 동일 휴대폰이 있는지. originalPhone 보관용 컬럼 인덱스 기반. */
  boolean existsByPhone(String phone);

  /**
   * 재가입 검출 (1 row 모델 전용): 현재 user_id 에 과거 탈퇴 기록이 있는지. 같은 소셜 계정으로 재가입한 경우 user row 가 재활성화되므로 user_id
   * 가 동일.
   */
  boolean existsByUser_Id(Long userId);

  /** Cross-social 재가입 검출: 다른 user_id(=다른 소셜계정 row)에 동일 휴대폰 탈퇴 기록 존재. 차단 대상 (다른 소셜로 이미 가입한 적 있음). */
  boolean existsByPhoneAndUser_IdNot(String phone, Long userId);
}
