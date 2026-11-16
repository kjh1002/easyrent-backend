package com.easyrent.backend.domain.v1.faq.service;

import com.easyrent.backend.domain.v1.faq.dto.FaqResponses.FaqDetail;
import com.easyrent.backend.domain.v1.faq.dto.FaqResponses.FaqGroup;
import com.easyrent.backend.domain.v1.faq.dto.FaqResponses.FaqSummary;
import com.easyrent.backend.domain.v1.faq.entity.Faq;
import com.easyrent.backend.domain.v1.faq.repository.FaqRepository;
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
public class FaqService {

  private final FaqRepository faqRepository;
  private final com.easyrent.backend.domain.v1.payment.service.PreSettlementService
      preSettlementService;

  /** 활성 FAQ를 카테고리별로 그룹핑하여 반환 */
  public List<FaqGroup> getActiveFaqsGrouped() {
    List<Faq> faqs = faqRepository.findByActiveTrueOrderByCategoryCodeAscSortOrderAscIdAsc();

    Map<String, List<Faq>> byCategory =
        faqs.stream().collect(Collectors.groupingBy(Faq::getCategoryCode));

    return byCategory.entrySet().stream()
        .map(
            entry -> {
              List<Faq> groupFaqs = entry.getValue();
              String categoryCode = entry.getKey();
              String categoryName =
                  groupFaqs.isEmpty() ? categoryCode : groupFaqs.get(0).getCategoryName();

              return FaqGroup.builder()
                  .categoryCode(categoryCode)
                  .categoryName(categoryName)
                  .items(
                      groupFaqs.stream()
                          .map(f -> FaqSummary.builder().id(f.getId()).title(f.getTitle()).build())
                          .toList())
                  .build();
            })
        .toList();
  }

  /** FAQ 상세 조회 */
  public FaqDetail getFaqDetail(Long id) {
    Faq faq =
        faqRepository
            .findById(id)
            .orElseThrow(() -> new CustomException(ErrorCode.RESOURCE_NOT_FOUND));

    return FaqDetail.builder()
        .categoryCode(faq.getCategoryCode())
        .categoryName(faq.getCategoryName())
        .title(faq.getTitle())
        .content(preSettlementService.feeNotice(faq.getContent()))
        .build();
  }
}
