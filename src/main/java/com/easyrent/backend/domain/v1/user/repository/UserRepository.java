package com.easyrent.backend.domain.v1.user.repository;

import com.easyrent.backend.domain.v1.user.entity.User;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<User, Long> {

  Optional<User> findByEmail(String email);

  Optional<User> findByProviderAndProviderId(String provider, String providerId);

  Optional<User> findByProviderAndProviderIdAndDeletedFalse(String provider, String providerId);

  /**
   * 같은 소셜계정으로 여러 번 가입/탈퇴 반복 시 deleted=true row가 N개 누적될 수 있음. 가장 최근 탈퇴 row 1건만 가져와서 복구 윈도우/재가입 판정에
   * 사용.
   */
  Optional<User> findFirstByProviderAndProviderIdAndDeletedTrueOrderByDeletedAtDesc(
      String provider, String providerId);

  boolean existsByPhone(String phone);

  Optional<User> findByPhoneAndDeletedFalse(String phone);

  Optional<User> findByIdAndDeletedFalse(Long id);

  @Query("SELECT u FROM User u WHERE u.deleted = true AND u.deletedAt < :threshold")
  List<User> findByDeletedTrueAndDeletedAtBefore(
      @Param("threshold") java.time.LocalDateTime threshold);

  Optional<User> findByPhoneAndDeletedTrue(String phone);

  long countByReferralCode(String referralCode);

  boolean existsByMemberCode(String memberCode);

  Optional<User> findByMemberCode(String memberCode);

  long countByReferredBy(Long referredBy);

  long countByReferredByAndReferralRewardedAtIsNotNull(Long referredBy);

  boolean existsByPhoneHmac(String phoneHmac);

  List<User> findByIdGreaterThanAndDeletedFalseAndPhoneIsNotNullAndPhoneHmacIsNullOrderByIdAsc(
      Long id, Pageable pageable);

  @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
  @Query("SELECT u FROM User u WHERE u.id = :id")
  Optional<User> findByIdForUpdate(@Param("id") Long id);

  java.util.Optional<User> findByReferralCodeAndDeletedFalse(String referralCode);

  @Query(
      "SELECT u FROM User u WHERE u.deleted = false AND "
          + "(:search IS NULL OR u.name LIKE %:search% OR u.email LIKE %:search% OR u.phone LIKE %:search%) "
          + "AND (:provider IS NULL OR u.provider = :provider)")
  Page<User> findAllForAdmin(
      @Param("search") String search, @Param("provider") String provider, Pageable pageable);

  Page<User> findByDeletedFalse(Pageable pageable);

  Page<User> findByDeletedTrue(Pageable pageable);

  long countByDeletedFalse();

  long countByDeletedTrue();

  @Query(
      "SELECT COUNT(u) FROM User u WHERE u.deleted = false AND "
          + "YEAR(u.createdAt) = :year AND MONTH(u.createdAt) = :month")
  long countByCreatedAtMonth(@Param("year") int year, @Param("month") int month);

  /**
   * FCM 무효 토큰 일괄 정리. UNREGISTERED/INVALID_ARGUMENT 응답을 받은 사용자의 device_token을 NULL로 세팅한다.
   *
   * @param ids 정리할 사용자 ID 컬렉션
   * @return 영향받은 행 수
   */
  @Modifying(clearAutomatically = true)
  @Query("UPDATE User u SET u.deviceToken = NULL WHERE u.id IN :ids")
  int clearDeviceTokens(@Param("ids") Collection<Long> ids);

  /**
   * 휴면 전환 대상: 활성 사용자 중 lastLoginAt 이 threshold 이전(=오래 미접속). null lastLoginAt 은 createdAt 으로 대체해 비교
   * (가입만 하고 한 번도 접속 안 한 케이스 포함).
   */
  @Query(
      "SELECT u FROM User u WHERE u.deleted = false AND u.status = "
          + "com.easyrent.backend.domain.v1.user.entity.UserStatus.ACTIVE "
          + "AND COALESCE(u.lastLoginAt, u.createdAt) < :threshold")
  List<User> findDormancyCandidates(@Param("threshold") java.time.LocalDateTime threshold);

  /**
   * 휴면 예정 안내 발송 대상: 위 조건 + 아직 통지 미발송(또는 이전 통지 후 다시 접속 → 재통지 필요). lastLoginAt 이 dormancyNoticeSentAt
   * 보다 최근이면 활동 재개로 보고 새 통지 필요.
   */
  @Query(
      "SELECT u FROM User u WHERE u.deleted = false AND u.status = "
          + "com.easyrent.backend.domain.v1.user.entity.UserStatus.ACTIVE "
          + "AND COALESCE(u.lastLoginAt, u.createdAt) < :threshold "
          + "AND (u.dormancyNoticeSentAt IS NULL "
          + "     OR u.dormancyNoticeSentAt < COALESCE(u.lastLoginAt, u.createdAt))")
  List<User> findDormancyNoticeCandidates(@Param("threshold") java.time.LocalDateTime threshold);

  /** 광고성 수신 동의 2년 재확인 대상: 동의 중이고 동의일이 threshold 이전이며, 마지막 안내도 threshold 이전(또는 없음). */
  @Query(
      "SELECT u FROM User u WHERE u.deleted = false AND u.notificationMarketing = true "
          + "AND u.marketingAgreedAt < :threshold "
          + "AND (u.marketingReconfirmNoticeSentAt IS NULL "
          + "     OR u.marketingReconfirmNoticeSentAt < :threshold)")
  List<User> findMarketingReconfirmCandidates(
      @Param("threshold") java.time.LocalDateTime threshold);

  /** 광고 문자 수신 대상 휴대폰 — 정상(ACTIVE) 회원 중 광고성 수신 동의자만. */
  @Query(
      "SELECT DISTINCT u.phone FROM User u WHERE u.deleted = false "
          + "AND u.status = com.easyrent.backend.domain.v1.user.entity.UserStatus.ACTIVE "
          + "AND u.notificationMarketing = true AND u.phone IS NOT NULL AND u.phone <> ''")
  List<String> findMarketingSmsPhones();

  /** {@link #findMarketingSmsPhones()} 와 같은 조건에 대상 회원 ID 를 추가로 제한. */
  @Query(
      "SELECT DISTINCT u.phone FROM User u WHERE u.id IN :ids AND u.deleted = false "
          + "AND u.status = com.easyrent.backend.domain.v1.user.entity.UserStatus.ACTIVE "
          + "AND u.notificationMarketing = true AND u.phone IS NOT NULL AND u.phone <> ''")
  List<String> findMarketingSmsPhonesByIdIn(@Param("ids") java.util.Collection<Long> ids);
}
