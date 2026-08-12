package com.easyrent.backend.domain.v1.notice.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;

public class NoticeResponses {

  @Getter
  @Builder
  @Schema(description = "이전글/다음글 네비게이션용")
  public static class NoticeNavItem {

    private final Long id;
    private final String title;
  }

  @Getter
  @Builder
  @Schema(description = "공지 목록 항목")
  public static class NoticeSummary {

    private final Long id;
    private final String title;

    @Schema(description = "노출용 날짜 (yyyy.MM.dd)")
    private final String dateDisplay;

    private final Boolean isNew;
  }

  @Getter
  @Builder
  @Schema(description = "공지 상세 (이전글/다음글 제목 포함)")
  public static class NoticeDetail {

    private final Long id;
    private final String categoryCode;
    private final String categoryName;
    private final String title;
    private final String content;

    @Schema(description = "노출용 날짜 (yyyy.MM.dd)")
    private final String dateDisplay;

    private final Boolean isNew;

    @Schema(description = "이전글 (없으면 null)")
    private final NoticeNavItem previousNotice;

    @Schema(description = "다음글 (없으면 null)")
    private final NoticeNavItem nextNotice;
  }
}
