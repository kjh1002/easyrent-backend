package com.easyrent.backend.domain.v1.notification.controller;

import com.easyrent.backend.domain.v1.notification.dto.NotificationPageResponse;
import com.easyrent.backend.domain.v1.notification.dto.NotificationReadAllResponse;
import com.easyrent.backend.domain.v1.notification.dto.NotificationReadResponse;
import com.easyrent.backend.domain.v1.notification.entity.Notification.NotificationType;
import com.easyrent.backend.domain.v1.notification.service.NotificationQueryService;
import com.easyrent.backend.domain.v1.notification.service.NotificationService;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.global.common.MessageResponse;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@Tag(name = "알림", description = "알림 API")
public class NotificationController {

  private final NotificationQueryService notificationQueryService;
  private final NotificationService notificationService;
  private final UserRepository userRepository;

  @Operation(summary = "전체 읽음 처리", description = "내 알림 전체를 읽음으로 표시")
  @ApiResponse(responseCode = "200", description = "성공")
  @PatchMapping("/read-all")
  public ResponseEntity<NotificationReadAllResponse> markAllAsRead(
      @AuthenticationPrincipal UserPrincipal userPrincipal) {
    NotificationReadAllResponse response =
        notificationQueryService.markAllAsRead(userPrincipal.getId());
    return ResponseEntity.ok(response);
  }

  @Operation(summary = "알림 목록 조회", description = "내 알림 목록 조회 (읽음 여부 필터, 페이징)")
  @ApiResponse(responseCode = "200", description = "성공")
  @GetMapping
  public ResponseEntity<NotificationPageResponse> getNotifications(
      @AuthenticationPrincipal UserPrincipal userPrincipal,
      @RequestParam(required = false) Boolean isRead,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    NotificationPageResponse response =
        notificationQueryService.getNotifications(userPrincipal.getId(), isRead, page, size);
    return ResponseEntity.ok(response);
  }

  @Operation(summary = "알림 읽음 처리", description = "특정 알림을 읽음으로 표시")
  @ApiResponse(responseCode = "200", description = "성공")
  @PatchMapping("/{id}/read")
  public ResponseEntity<NotificationReadResponse> markAsRead(
      @AuthenticationPrincipal UserPrincipal userPrincipal, @PathVariable Long id) {
    NotificationReadResponse response =
        notificationQueryService.markAsRead(userPrincipal.getId(), id);
    return ResponseEntity.ok(response);
  }

  @Operation(summary = "테스트 알림 전송", description = "즉시 알림 생성 및 FCM 푸시 전송 (테스트용)")
  @ApiResponse(responseCode = "200", description = "성공")
  @PostMapping("/test/send")
  public ResponseEntity<MessageResponse> sendTestNotification(
      @AuthenticationPrincipal UserPrincipal userPrincipal,
      @RequestParam NotificationType type,
      @RequestParam String message) {
    User user =
        userRepository
            .findById(userPrincipal.getId())
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    notificationService.createAndSendNotification(user, type, "테스트 알림", message, null, null);

    return ResponseEntity.ok(new MessageResponse("테스트 알림이 전송되었습니다."));
  }
}
