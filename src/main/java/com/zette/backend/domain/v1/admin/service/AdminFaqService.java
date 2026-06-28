package com.zette.backend.domain.v1.admin.service;

import com.zette.backend.domain.v1.faq.entity.Faq;
import com.zette.backend.domain.v1.faq.repository.FaqRepository;
import com.zette.backend.global.exception.CustomException;
import com.zette.backend.global.exception.ErrorCode;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminFaqService {

  private final FaqRepository faqRepository;

  public Faq create(
      String categoryCode,
      String categoryName,
      String title,
      String content,
      Integer sortOrder,
      Boolean active) {
    Faq faq =
        Faq.builder()
            .categoryCode(categoryCode)
            .categoryName(categoryName)
            .title(title)
            .content(content)
            .sortOrder(sortOrder)
            .active(active)
            .build();
    return faqRepository.save(faq);
  }

  public Faq update(
      Long id,
      String categoryCode,
      String categoryName,
      String title,
      String content,
      Integer sortOrder,
      Boolean active) {
    Faq faq =
        faqRepository
            .findById(id)
            .orElseThrow(() -> new CustomException(ErrorCode.RESOURCE_NOT_FOUND));

    faq.update(categoryCode, categoryName, title, content, sortOrder, active);
    return faq;
  }

  @Transactional(readOnly = true)
  public List<Faq> getAll() {
    return faqRepository.findAll();
  }
}
