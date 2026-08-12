package com.easyrent.backend.domain.v1.notice.controller;

import com.easyrent.backend.domain.v1.notice.dto.NoticeResponses.NoticeDetail;
import com.easyrent.backend.domain.v1.notice.dto.NoticeResponses.NoticeSummary;
import com.easyrent.backend.domain.v1.notice.service.NoticeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 공지사항 공개 API - 목록(카테고리/검색), 상세(이전글/다음글) */
@RestController
@RequestMapping("/api/v1/public/notices")
@RequiredArgsConstructor
@Tag(name = "공개 - 공지사항", description = "공지사항 조회 API")
public class NoticeController {

  private final NoticeService noticeService;

  @GetMapping
  @Operation(summary = "공지 목록", description = "카테고리·검색 필터, 최신순. category: 전체(생략), EVENT, OPERATION")
  public ResponseEntity<List<NoticeSummary>> getNotices(
      @Parameter(description = "EVENT | OPERATION, 비우면 전체") @RequestParam(required = false)
          String category,
      @Parameter(description = "제목·본문 검색") @RequestParam(required = false) String keyword) {
    List<NoticeSummary> list = noticeService.getNotices(category, keyword);
    return ResponseEntity.ok(list);
  }

  @GetMapping("/{id}")
  @Operation(summary = "공지 상세", description = "본문 + 이전글/다음글 ID. category/keyword 동일 시 목록 순서와 일치")
  public ResponseEntity<NoticeDetail> getNoticeDetail(
      @PathVariable Long id,
      @RequestParam(required = false) String category,
      @RequestParam(required = false) String keyword) {
    NoticeDetail detail = noticeService.getNoticeDetail(id, category, keyword);
    return ResponseEntity.ok(detail);
  }
}
