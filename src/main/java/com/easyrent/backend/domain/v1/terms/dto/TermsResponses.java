package com.easyrent.backend.domain.v1.terms.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.Builder;
import lombok.Getter;

public class TermsResponses {

  @Getter
  @Builder
  @Schema(description = "약관 항목 요약")
  public static class TermsSummary {

    @Schema(description = "약관 코드 (예: SERVICE, PRIVACY)")
    private final String code;

    @Schema(description = "약관 제목 (예: 이용약관)")
    private final String title;

    @Schema(description = "필수 여부", example = "true")
    private final boolean required;
  }

  @Getter
  @Builder
  @Schema(description = "카테고리별 약관 목록")
  public static class TermsGroup {

    @Schema(description = "약관 카테고리 코드 (REQUIRED / OPTIONAL / POLICY 등)", example = "REQUIRED")
    private final String category;

    @Schema(description = "약관 항목 목록")
    private final List<TermsSummary> items;
  }

  @Getter
  @Builder
  @Schema(description = "약관 상세 응답")
  public static class TermsDetail {

    @Schema(description = "약관 코드 (예: SERVICE)")
    private final String code;

    @Schema(description = "약관 카테고리 코드", example = "REQUIRED")
    private final String category;

    @Schema(description = "약관 제목")
    private final String title;

    @Schema(description = "필수 여부", example = "true")
    private final boolean required;

    @Schema(description = "약관 버전", example = "v1.0")
    private final String version;

    @Schema(description = "약관 본문 내용 (마크다운 또는 텍스트)")
    private final String content;
  }
}
