package com.easyrent.backend.domain.v1.contract.repository;

import com.easyrent.backend.domain.v1.contract.entity.ContractFileVersion;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ContractFileVersionRepository extends JpaRepository<ContractFileVersion, Long> {

  List<ContractFileVersion> findByContractIdOrderByVersionNumberDesc(Long contractId);

  @Query("SELECT MAX(v.versionNumber) FROM ContractFileVersion v WHERE v.contract.id = :contractId")
  Optional<Integer> findMaxVersionNumberByContractId(@Param("contractId") Long contractId);
}
