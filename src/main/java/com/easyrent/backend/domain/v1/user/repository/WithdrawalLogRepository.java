package com.easyrent.backend.domain.v1.user.repository;

import com.easyrent.backend.domain.v1.user.entity.WithdrawalLog;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface WithdrawalLogRepository extends JpaRepository<WithdrawalLog, Long> {

  /** 복구 대상: 같은 번호의 가장 최근 탈퇴 로그 1건 (탈퇴→복구→재탈퇴로 여러 건일 수 있다). */
  default Optional<WithdrawalLog> findLatestByPhone(String phone) {
    return findByPhoneAndUser_DeletedTrueOrderByCreatedAtDesc(phone, PageRequest.of(0, 1)).stream()
        .findFirst();
  }

  List<WithdrawalLog> findByPhoneAndUser_DeletedTrueOrderByCreatedAtDesc(
      String phone, Pageable pageable);

  /** 탈퇴일로부터 1년 지난 phone_hmac 파기 — 재가입 제한 기간 종료 (개인정보 처리방침 고지). */
  @Modifying
  @Query(
      "UPDATE WithdrawalLog wl SET wl.phoneHmac = null "
          + "WHERE wl.createdAt < :cutoff AND wl.phoneHmac IS NOT NULL")
  int purgePhoneHmacBefore(@Param("cutoff") LocalDateTime cutoff);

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

  /**
   * Cross-social 재가입 검출(HMAC 기반). 원본 phone 이 파기(null)되어도 phone_hmac 은 유지되므로 복구창이 지난 뒤에도 계속 동작한다.
   */
  boolean existsByPhoneHmacAndUser_IdNot(String phoneHmac, Long userId);

  /** 현재 키·이전 키 HMAC 중 하나라도 일치 (키 분리 이전에 기록된 탈퇴 로그 대조용). */
  boolean existsByPhoneHmacInAndUser_IdNot(java.util.Collection<String> phoneHmacs, Long userId);

  /** phone_hmac backfill 대상: 원본 phone 은 남아있는데 hmac 이 아직 없는 행. 청크 단위로 조회한다. */
  List<WithdrawalLog> findByPhoneIsNotNullAndPhoneHmacIsNull(Pageable pageable);

  /**
   * 복구창(30일) 지난 탈퇴 로그의 원본 PII(phone/email/name) 익명화(null). 복구는 30일 내에만 가능하므로 그 후 원본은 불필요. FK/이력 보존을
   * 위해 row 삭제 대신 PII 필드만 null 처리한다. phone_hmac 과 user_id 는 재가입 탐지를 위해 유지한다. 익명화된 행 수 반환.
   */
  @Modifying
  @Query(
      "UPDATE WithdrawalLog wl SET wl.phone = null, wl.email = null, wl.name = null "
          + "WHERE wl.createdAt < :cutoff "
          + "AND (wl.phone IS NOT NULL OR wl.email IS NOT NULL OR wl.name IS NOT NULL)")
  int anonymizeExpired(@Param("cutoff") LocalDateTime cutoff);
}
