package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.domain.v1.admin.service.AdminNoticeService;
import com.easyrent.backend.domain.v1.notice.entity.Notice;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import lombok.Builder;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 관리자 공지사항 API (ADMIN 전용) */
@RestController
@RequestMapping("/api/v1/admin/notices")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "관리자 - 공지사항", description = "관리자 공지사항 CRUD API")
@SecurityRequirement(name = "JWT")
public class AdminNoticeController {

  private final AdminNoticeService adminNoticeService;

  @Getter
  public static class NoticeRequest {
    @NotBlank private String categoryCode;
    @NotBlank private String categoryName;
    @NotBlank private String title;
    @NotBlank private String content;
    @NotNull private LocalDate publishedAt;
    @NotNull private Integer sortOrder;
    @NotNull private Boolean active;
    private Boolean isNew; // optional, default false
  }

  @Getter
  @Builder
  public static class NoticeResponse {
    private final Long id;
    private final String categoryCode;
    private final String categoryName;
    private final String title;
    private final String content;
    private final LocalDate publishedAt;
    private final Integer sortOrder;
    private final Boolean active;
    private final Boolean isNew;
  }

  @PostMapping
  @Operation(summary = "공지 생성")
  public ResponseEntity<NoticeResponse> create(@RequestBody NoticeRequest request) {
    Notice notice =
        adminNoticeService.create(
            request.getCategoryCode(),
            request.getCategoryName(),
            request.getTitle(),
            request.getContent(),
            request.getPublishedAt(),
            request.getSortOrder(),
            request.getActive(),
            request.getIsNew());
    return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(notice));
  }

  @PutMapping("/{id}")
  @Operation(summary = "공지 수정")
  public ResponseEntity<NoticeResponse> update(
      @PathVariable Long id, @RequestBody NoticeRequest request) {
    Notice notice =
        adminNoticeService.update(
            id,
            request.getCategoryCode(),
            request.getCategoryName(),
            request.getTitle(),
            request.getContent(),
            request.getPublishedAt(),
            request.getSortOrder(),
            request.getActive(),
            request.getIsNew());
    return ResponseEntity.ok(toResponse(notice));
  }

  @GetMapping
  @Operation(summary = "공지 전체 목록", description = "전체 공지 (비활성 포함), 최신순")
  public ResponseEntity<List<NoticeResponse>> getAll() {
    List<NoticeResponse> list = adminNoticeService.getAll().stream().map(this::toResponse).toList();
    return ResponseEntity.ok(list);
  }

  private NoticeResponse toResponse(Notice n) {
    return NoticeResponse.builder()
        .id(n.getId())
        .categoryCode(n.getCategoryCode())
        .categoryName(n.getCategoryName())
        .title(n.getTitle())
        .content(n.getContent())
        .publishedAt(n.getPublishedAt())
        .sortOrder(n.getSortOrder())
        .active(n.getActive())
        .isNew(n.getIsNew())
        .build();
  }
}
