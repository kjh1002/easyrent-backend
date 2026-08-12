package com.easyrent.backend.domain.v1.admin.service;

import com.easyrent.backend.domain.v1.terms.entity.TermsAgreement;
import com.easyrent.backend.domain.v1.terms.repository.TermsAgreementRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminTermsService {

  private final TermsAgreementRepository termsAgreementRepository;

  public TermsAgreement create(
      String code,
      String category,
      String title,
      boolean required,
      String version,
      boolean active,
      String content) {
    TermsAgreement agreement =
        TermsAgreement.builder()
            .code(code)
            .category(category)
            .title(title)
            .isRequired(required)
            .version(version)
            .isActive(active)
            .content(content)
            .build();

    return termsAgreementRepository.save(agreement);
  }

  public TermsAgreement update(
      Integer id,
      String code,
      String category,
      String title,
      Boolean required,
      String version,
      Boolean active,
      String content) {
    TermsAgreement agreement =
        termsAgreementRepository
            .findById(id)
            .orElseThrow(() -> new CustomException(ErrorCode.RESOURCE_NOT_FOUND));

    agreement.update(code, category, title, required, version, active, content);
    return agreement;
  }

  @Transactional(readOnly = true)
  public List<TermsAgreement> getAll() {
    return termsAgreementRepository.findAll();
  }
}
