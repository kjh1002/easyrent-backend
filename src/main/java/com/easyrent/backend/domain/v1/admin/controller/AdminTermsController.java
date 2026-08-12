package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.domain.v1.admin.service.AdminTermsService;
import com.easyrent.backend.domain.v1.terms.entity.TermsAgreement;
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

/** 관리자 약관 관리 API (ADMIN 전용) */
@RestController
@RequestMapping("/api/v1/admin/terms")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "관리자 - 약관", description = "관리자 약관/정책 관리 API")
@SecurityRequirement(name = "JWT")
public class AdminTermsController {

  private final AdminTermsService adminTermsService;

  @Getter
  public static class TermsCreateRequest {
    @NotBlank private String code;
    @NotBlank private String category;
    @NotBlank private String title;
    @NotNull private Boolean required;
    @NotBlank private String version;
    @NotNull private Boolean active;
    @NotBlank private String content;
  }

  @Getter
  @Builder
  public static class TermsResponse {
    private final Integer id;
    private final String code;
    private final String category;
    private final String title;
    private final Boolean required;
    private final String version;
    private final Boolean active;
  }

  @PostMapping
  @Operation(summary = "약관 생성", description = "새 약관/정책 생성")
  public ResponseEntity<TermsResponse> create(@RequestBody TermsCreateRequest request) {
    TermsAgreement agreement =
        adminTermsService.create(
            request.getCode(),
            request.getCategory(),
            request.getTitle(),
            request.getRequired(),
            request.getVersion(),
            request.getActive(),
            request.getContent());

    return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(agreement));
  }

  @PutMapping("/{id}")
  @Operation(summary = "약관 수정", description = "약관/정책 수정")
  public ResponseEntity<TermsResponse> update(
      @PathVariable Integer id, @RequestBody TermsCreateRequest request) {
    TermsAgreement agreement =
        adminTermsService.update(
            id,
            request.getCode(),
            request.getCategory(),
            request.getTitle(),
            request.getRequired(),
            request.getVersion(),
            request.getActive(),
            request.getContent());

    return ResponseEntity.ok(toResponse(agreement));
  }

  @GetMapping
  @Operation(summary = "약관 전체 목록", description = "모든 약관/정책 목록 조회")
  public ResponseEntity<List<TermsResponse>> getAll() {
    List<TermsResponse> list = adminTermsService.getAll().stream().map(this::toResponse).toList();
    return ResponseEntity.ok(list);
  }

  private TermsResponse toResponse(TermsAgreement agreement) {
    return TermsResponse.builder()
        .id(agreement.getId())
        .code(agreement.getCode())
        .category(agreement.getCategory())
        .title(agreement.getTitle())
        .required(agreement.getIsRequired())
        .version(agreement.getVersion())
        .active(agreement.getIsActive())
        .build();
  }
}
