package com.easyrent.backend.domain.v1.faq.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.Builder;
import lombok.Getter;

public class FaqResponses {

  @Getter
  @Builder
  @Schema(description = "FAQ 항목 요약")
  public static class FaqSummary {

    @Schema(description = "FAQ ID", example = "1")
    private final Long id;

    @Schema(description = "질문 제목", example = "월세 결제는 언제 이루어지나요?")
    private final String title;
  }

  @Getter
  @Builder
  @Schema(description = "카테고리별 FAQ 목록")
  public static class FaqGroup {

    @Schema(description = "카테고리 코드", example = "PAYMENT")
    private final String categoryCode;

    @Schema(description = "카테고리 이름", example = "결제")
    private final String categoryName;

    @Schema(description = "FAQ 항목 목록")
    private final List<FaqSummary> items;
  }

  @Getter
  @Builder
  @Schema(description = "FAQ 상세 응답")
  public static class FaqDetail {

    @Schema(description = "카테고리 코드", example = "PAYMENT")
    private final String categoryCode;

    @Schema(description = "카테고리 이름", example = "결제")
    private final String categoryName;

    @Schema(description = "질문 제목")
    private final String title;

    @Schema(description = "본문 내용 (마크다운/텍스트)")
    private final String content;
  }
}
