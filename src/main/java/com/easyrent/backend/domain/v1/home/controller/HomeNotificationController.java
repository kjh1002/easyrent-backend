package com.easyrent.backend.domain.v1.home.controller;

import com.easyrent.backend.domain.v1.home.dto.NotificationResponse;
import com.easyrent.backend.domain.v1.home.service.HomeNotificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "홈 - 공지", description = "홈 화면 공지 관련 API")
@RestController
@RequestMapping("/api/v1/public/home")
@RequiredArgsConstructor
public class HomeNotificationController {

  private final HomeNotificationService homeNotificationService;

  @Operation(summary = "공지 목록 조회", description = "홈 화면에 표시할 활성화된 공지 목록을 조회합니다.")
  @GetMapping("/notifications")
  public ResponseEntity<List<NotificationResponse>> getNotifications() {
    List<NotificationResponse> notifications = homeNotificationService.getActiveNotifications();
    return ResponseEntity.ok(notifications);
  }
}
