package com.easyrent.backend.domain.v1.terms.repository;

import com.easyrent.backend.domain.v1.terms.entity.TermsAgreement;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TermsAgreementRepository extends JpaRepository<TermsAgreement, Integer> {

  List<TermsAgreement> findByIsActiveTrueOrderByIsRequiredDescCategoryAscIdAsc();

  Optional<TermsAgreement> findByCodeAndIsActiveTrue(String code);
}
