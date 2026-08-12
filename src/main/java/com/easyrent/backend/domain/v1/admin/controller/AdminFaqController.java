package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.domain.v1.admin.service.AdminFaqService;
import com.easyrent.backend.domain.v1.faq.entity.Faq;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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

/** 관리자 FAQ 관리 API (ADMIN 전용) */
@RestController
@RequestMapping("/api/v1/admin/faqs")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "관리자 - FAQ", description = "관리자 FAQ 관리 API")
@SecurityRequirement(name = "JWT")
public class AdminFaqController {

  private final AdminFaqService adminFaqService;

  @Getter
  public static class FaqRequest {
    @NotBlank private String categoryCode;
    @NotBlank private String categoryName;
    @NotBlank private String title;
    @NotBlank private String content;
    @NotNull private Integer sortOrder;
    @NotNull private Boolean active;
  }

  @Getter
  @Builder
  public static class FaqResponse {
    private final Long id;
    private final String categoryCode;
    private final String categoryName;
    private final String title;
    private final String content;
    private final Integer sortOrder;
    private final Boolean active;
  }

  @PostMapping
  @Operation(summary = "FAQ 생성", description = "새 FAQ 생성")
  public ResponseEntity<FaqResponse> create(@RequestBody FaqRequest request) {
    Faq faq =
        adminFaqService.create(
            request.getCategoryCode(),
            request.getCategoryName(),
            request.getTitle(),
            request.getContent(),
            request.getSortOrder(),
            request.getActive());
    return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(faq));
  }

  @PutMapping("/{id}")
  @Operation(summary = "FAQ 수정", description = "FAQ 내용 수정")
  public ResponseEntity<FaqResponse> update(
      @PathVariable Long id, @RequestBody FaqRequest request) {
    Faq faq =
        adminFaqService.update(
            id,
            request.getCategoryCode(),
            request.getCategoryName(),
            request.getTitle(),
            request.getContent(),
            request.getSortOrder(),
            request.getActive());
    return ResponseEntity.ok(toResponse(faq));
  }

  @GetMapping
  @Operation(summary = "FAQ 전체 목록", description = "모든 FAQ 목록 조회")
  public ResponseEntity<List<FaqResponse>> getAll() {
    List<FaqResponse> list = adminFaqService.getAll().stream().map(this::toResponse).toList();
    return ResponseEntity.ok(list);
  }

  private FaqResponse toResponse(Faq faq) {
    return FaqResponse.builder()
        .id(faq.getId())
        .categoryCode(faq.getCategoryCode())
        .categoryName(faq.getCategoryName())
        .title(faq.getTitle())
        .content(faq.getContent())
        .sortOrder(faq.getSortOrder())
        .active(faq.getActive())
        .build();
  }
}
