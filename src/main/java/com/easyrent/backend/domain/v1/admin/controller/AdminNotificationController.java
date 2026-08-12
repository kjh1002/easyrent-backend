package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.domain.v1.admin.dto.BroadcastNotificationRequest;
import com.easyrent.backend.domain.v1.admin.service.AdminNotificationService;
import com.easyrent.backend.global.common.MessageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 관리자 알림 API */
@RestController
@RequestMapping("/api/v1/admin/notifications")
@RequiredArgsConstructor
@Tag(name = "Admin Notification", description = "관리자 알림 API")
public class AdminNotificationController {

  private final AdminNotificationService adminNotificationService;

  /**
   * 알림 일괄 전송
   *
   * @param request 알림 전송 요청
   * @return 성공 메시지
   */
  @PostMapping("/broadcast")
  @PreAuthorize("hasRole('ADMIN')")
  @Operation(summary = "알림 일괄 전송", description = "전체 또는 특정 사용자에게 알림을 일괄 전송합니다")
  public ResponseEntity<MessageResponse> broadcastNotification(
      @Valid @RequestBody BroadcastNotificationRequest request) {

    adminNotificationService.broadcastNotification(request);

    return ResponseEntity.ok(MessageResponse.builder().message("알림이 성공적으로 전송되었습니다").build());
  }
}
