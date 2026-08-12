package com.easyrent.backend.domain.v1.admin.repository;

import com.easyrent.backend.domain.v1.admin.entity.AdminAccount;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AdminAccountRepository extends JpaRepository<AdminAccount, Long> {
  Optional<AdminAccount> findByUsername(String username);

  boolean existsByUsername(String username);
}
