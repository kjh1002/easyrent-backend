package com.zette.backend.domain.v1.user.repository;

import com.zette.backend.domain.v1.user.entity.BankAccount;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BankAccountRepository extends JpaRepository<BankAccount, Long> {

  List<BankAccount> findByUserIdAndDeletedFalseOrderByIsDefaultDescCreatedAtAsc(Long userId);

  Optional<BankAccount> findByIdAndUserIdAndDeletedFalse(Long id, Long userId);

  List<BankAccount> findByDeletedFalse();
}
