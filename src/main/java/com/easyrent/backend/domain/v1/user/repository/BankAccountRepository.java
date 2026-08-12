package com.easyrent.backend.domain.v1.user.repository;

import com.easyrent.backend.domain.v1.user.entity.BankAccount;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface BankAccountRepository extends JpaRepository<BankAccount, Long> {

  List<BankAccount> findByUserIdAndDeletedFalseOrderByIsDefaultDescCreatedAtAsc(Long userId);

  Optional<BankAccount> findByIdAndUserIdAndDeletedFalse(Long id, Long userId);

  List<BankAccount> findByDeletedFalse();

  /** 키 로테이션 대상(현재 키 버전이 아닌 계좌) 건수. keyVersion null 은 1 로 간주. */
  @Query(
      "SELECT COUNT(b) FROM BankAccount b WHERE b.deleted = false "
          + "AND COALESCE(b.keyVersion, 1) <> :keyVersion")
  long countByKeyVersionNot(@Param("keyVersion") int keyVersion);

  /** 키 로테이션 대상 계좌를 id 커서 기준 오름차순으로 조회 (배치 재암호화용). */
  @Query(
      "SELECT b FROM BankAccount b WHERE b.deleted = false "
          + "AND COALESCE(b.keyVersion, 1) <> :keyVersion "
          + "AND b.id > :lastId ORDER BY b.id ASC")
  List<BankAccount> findForKeyRotation(
      @Param("keyVersion") int keyVersion, @Param("lastId") Long lastId, Pageable pageable);
}
