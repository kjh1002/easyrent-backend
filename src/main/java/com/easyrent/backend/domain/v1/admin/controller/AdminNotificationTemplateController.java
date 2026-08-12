package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.domain.v1.admin.dto.NotificationTemplateRequest;
import com.easyrent.backend.domain.v1.admin.dto.NotificationTemplateResponse;
import com.easyrent.backend.domain.v1.admin.dto.TemplatePreviewRequest;
import com.easyrent.backend.domain.v1.admin.dto.TemplatePreviewResponse;
import com.easyrent.backend.domain.v1.admin.service.AdminNotificationTemplateService;
import com.easyrent.backend.global.common.MessageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 관리자 알림 템플릿 관리 API */
@RestController
@RequestMapping("/api/v1/admin/notification-templates")
@RequiredArgsConstructor
@Tag(name = "Admin Notification Template", description = "관리자 알림 템플릿 관리 API")
public class AdminNotificationTemplateController {

  private final AdminNotificationTemplateService templateService;

  @GetMapping
  @PreAuthorize("hasRole('ADMIN')")
  @Operation(summary = "템플릿 목록 조회", description = "알림 템플릿 목록을 페이징하여 조회합니다")
  public ResponseEntity<Page<NotificationTemplateResponse>> getTemplates(
      @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC)
          Pageable pageable) {
    return ResponseEntity.ok(templateService.getTemplates(pageable));
  }

  @GetMapping("/{id}")
  @PreAuthorize("hasRole('ADMIN')")
  @Operation(summary = "템플릿 상세 조회", description = "특정 알림 템플릿의 상세 정보를 조회합니다")
  public ResponseEntity<NotificationTemplateResponse> getTemplate(@PathVariable Long id) {
    return ResponseEntity.ok(templateService.getTemplate(id));
  }

  @PostMapping
  @PreAuthorize("hasRole('ADMIN')")
  @Operation(summary = "템플릿 생성", description = "새로운 알림 템플릿을 생성합니다")
  public ResponseEntity<NotificationTemplateResponse> createTemplate(
      @Valid @RequestBody NotificationTemplateRequest request) {
    return ResponseEntity.ok(templateService.createTemplate(request));
  }

  @PutMapping("/{id}")
  @PreAuthorize("hasRole('ADMIN')")
  @Operation(summary = "템플릿 수정", description = "기존 알림 템플릿을 수정합니다")
  public ResponseEntity<NotificationTemplateResponse> updateTemplate(
      @PathVariable Long id, @Valid @RequestBody NotificationTemplateRequest request) {
    return ResponseEntity.ok(templateService.updateTemplate(id, request));
  }

  @DeleteMapping("/{id}")
  @PreAuthorize("hasRole('ADMIN')")
  @Operation(summary = "템플릿 삭제", description = "알림 템플릿을 삭제합니다")
  public ResponseEntity<MessageResponse> deleteTemplate(@PathVariable Long id) {
    templateService.deleteTemplate(id);
    return ResponseEntity.ok(MessageResponse.builder().message("템플릿이 성공적으로 삭제되었습니다").build());
  }

  @PatchMapping("/{id}/toggle")
  @PreAuthorize("hasRole('ADMIN')")
  @Operation(summary = "템플릿 활성화/비활성화", description = "알림 템플릿의 활성화 상태를 토글합니다")
  public ResponseEntity<NotificationTemplateResponse> toggleTemplate(@PathVariable Long id) {
    return ResponseEntity.ok(templateService.toggleTemplate(id));
  }

  @PostMapping("/preview")
  @PreAuthorize("hasRole('ADMIN')")
  @Operation(summary = "템플릿 미리보기", description = "변수가 치환된 템플릿 메시지를 미리 확인합니다")
  public ResponseEntity<TemplatePreviewResponse> previewTemplate(
      @Valid @RequestBody TemplatePreviewRequest request) {
    return ResponseEntity.ok(templateService.previewTemplate(request));
  }
}
