package com.easyrent.backend.domain.v1.faq.controller;

import com.easyrent.backend.domain.v1.faq.dto.FaqResponses.FaqDetail;
import com.easyrent.backend.domain.v1.faq.dto.FaqResponses.FaqGroup;
import com.easyrent.backend.domain.v1.faq.service.FaqService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** FAQ 공개 API - 앱/웹의 '자주 묻는 질문' 화면에서 사용 */
@RestController
@RequestMapping("/api/v1/public/faqs")
@RequiredArgsConstructor
@Tag(name = "공개 - FAQ", description = "FAQ 조회 API")
public class FaqController {

  private final FaqService faqService;

  @GetMapping
  @Operation(summary = "FAQ 목록 조회", description = "카테고리별 FAQ 목록 조회")
  public ResponseEntity<List<FaqGroup>> getFaqs() {
    List<FaqGroup> response = faqService.getActiveFaqsGrouped();
    return ResponseEntity.ok(response);
  }

  @GetMapping("/{id}")
  @Operation(summary = "FAQ 상세 조회", description = "FAQ ID 기준 상세 본문 조회")
  public ResponseEntity<FaqDetail> getFaqDetail(@PathVariable Long id) {
    FaqDetail response = faqService.getFaqDetail(id);
    return ResponseEntity.ok(response);
  }
}
