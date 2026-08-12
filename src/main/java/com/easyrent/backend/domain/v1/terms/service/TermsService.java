package com.easyrent.backend.domain.v1.terms.service;

import com.easyrent.backend.domain.v1.terms.dto.TermsResponses.TermsDetail;
import com.easyrent.backend.domain.v1.terms.dto.TermsResponses.TermsGroup;
import com.easyrent.backend.domain.v1.terms.dto.TermsResponses.TermsSummary;
import com.easyrent.backend.domain.v1.terms.entity.TermsAgreement;
import com.easyrent.backend.domain.v1.terms.repository.TermsAgreementRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TermsService {

  private final TermsAgreementRepository termsAgreementRepository;

  /** 활성화된 약관 목록을 카테고리별로 그룹핑하여 반환 */
  public List<TermsGroup> getActiveTermsGrouped() {
    List<TermsAgreement> agreements =
        termsAgreementRepository.findByIsActiveTrueOrderByIsRequiredDescCategoryAscIdAsc();

    Map<String, List<TermsAgreement>> byCategory =
        agreements.stream().collect(Collectors.groupingBy(TermsAgreement::getCategory));

    return byCategory.entrySet().stream()
        .map(
            entry ->
                TermsGroup.builder()
                    .category(entry.getKey())
                    .items(
                        entry.getValue().stream()
                            .map(
                                a ->
                                    TermsSummary.builder()
                                        .code(a.getCode())
                                        .title(a.getTitle())
                                        .required(Boolean.TRUE.equals(a.getIsRequired()))
                                        .build())
                            .toList())
                    .build())
        .toList();
  }

  /** 코드 기준 활성 약관 상세 조회 */
  public TermsDetail getActiveTermsDetail(String code) {
    TermsAgreement agreement =
        termsAgreementRepository
            .findByCodeAndIsActiveTrue(code)
            .orElseThrow(() -> new CustomException(ErrorCode.RESOURCE_NOT_FOUND));

    return TermsDetail.builder()
        .code(agreement.getCode())
        .category(agreement.getCategory())
        .title(agreement.getTitle())
        .required(Boolean.TRUE.equals(agreement.getIsRequired()))
        .version(agreement.getVersion())
        .content(agreement.getContent())
        .build();
  }
}
