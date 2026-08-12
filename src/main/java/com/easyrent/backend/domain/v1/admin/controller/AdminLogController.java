package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.domain.v1.admin.entity.AdminLog;
import com.easyrent.backend.domain.v1.admin.service.AdminLogService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/logs")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "관리자 - 감사 로그", description = "관리자 행동 감사 로그 조회 API")
@SecurityRequirement(name = "JWT")
public class AdminLogController {

  private final AdminLogService adminLogService;

  @GetMapping
  @Operation(summary = "감사 로그 목록", description = "관리자 행동 감사 로그 조회")
  public ResponseEntity<Page<AdminLog>> getLogs(
      @RequestParam(required = false) Long adminUserId,
      @RequestParam(required = false) String actionType,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    Pageable pageable = PageRequest.of(page, size);
    Page<AdminLog> logs;
    if (adminUserId != null) {
      logs = adminLogService.findByAdminUserId(adminUserId, pageable);
    } else if (actionType != null && !actionType.isBlank()) {
      logs = adminLogService.findByActionType(actionType, pageable);
    } else {
      logs = adminLogService.findAll(pageable);
    }
    return ResponseEntity.ok(logs);
  }

  @PatchMapping("/read")
  @Operation(summary = "로그 읽음 처리", description = "ids 목록 읽음 처리. ids 없으면 전체 읽음.")
  public ResponseEntity<Map<String, String>> markAsRead(
      @RequestBody(required = false) Map<String, List<Long>> body) {
    List<Long> ids = body != null ? body.get("ids") : null;
    if (ids == null || ids.isEmpty()) {
      adminLogService.markAllAsRead();
    } else {
      adminLogService.markAsRead(ids);
    }
    return ResponseEntity.ok(Map.of("message", "읽음 처리되었습니다."));
  }
}
