package com.easyrent.backend.domain.v1.admin.repository;

import com.easyrent.backend.domain.v1.admin.entity.Complex;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ComplexRepository extends JpaRepository<Complex, Long> {
  boolean existsByName(String name);
}
