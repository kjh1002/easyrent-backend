package com.easyrent.backend.domain.v1.notification.service;

import com.easyrent.backend.domain.v1.notification.dto.NotificationListResponse;
import com.easyrent.backend.domain.v1.notification.dto.NotificationPageResponse;
import com.easyrent.backend.domain.v1.notification.dto.NotificationReadAllResponse;
import com.easyrent.backend.domain.v1.notification.dto.NotificationReadResponse;
import com.easyrent.backend.domain.v1.notification.entity.Notification;
import com.easyrent.backend.domain.v1.notification.repository.NotificationRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationQueryService {

  public static final int RETENTION_DAYS = 7;

  private final NotificationRepository notificationRepository;

  public NotificationPageResponse getNotifications(
      Long userId, Boolean isRead, int page, int size) {
    Pageable pageable = PageRequest.of(page, size);
    LocalDateTime since = LocalDateTime.now().minusDays(RETENTION_DAYS);
    Page<Notification> notificationPage =
        notificationRepository.findByUserIdAndIsRead(userId, isRead, since, pageable);

    List<NotificationListResponse> notifications =
        notificationPage.getContent().stream()
            .map(
                n ->
                    NotificationListResponse.builder()
                        .id(n.getId())
                        .notificationType(n.getNotificationType().name())
                        .title(n.getTitle())
                        .message(n.getMessage())
                        .relatedId(n.getRelatedId())
                        .relatedType(n.getRelatedType())
                        .isRead(n.getIsRead())
                        .sentAt(n.getSentAt() != null ? n.getSentAt() : n.getCreatedAt())
                        .build())
            .toList();

    long unreadCount =
        notificationRepository.countByUserIdAndIsReadFalseAndSentAtGreaterThanEqual(userId, since);

    return NotificationPageResponse.builder()
        .notifications(notifications)
        .unreadCount(unreadCount)
        .totalPages(notificationPage.getTotalPages())
        .totalElements(notificationPage.getTotalElements())
        .currentPage(notificationPage.getNumber())
        .build();
  }

  @Transactional
  public NotificationReadResponse markAsRead(Long userId, Long notificationId) {
    Notification notification =
        notificationRepository
            .findById(notificationId)
            .orElseThrow(() -> new CustomException(ErrorCode.RESOURCE_NOT_FOUND));

    if (!notification.getUser().getId().equals(userId)) {
      throw new CustomException(ErrorCode.FORBIDDEN);
    }

    LocalDateTime now = LocalDateTime.now();
    notification.setIsRead(true);
    notification.setReadAt(now);
    notificationRepository.save(notification);

    return NotificationReadResponse.builder()
        .message("알림이 읽음 처리되었습니다.")
        .notificationId(notificationId)
        .readAt(now)
        .build();
  }

  @Transactional
  public NotificationReadAllResponse markAllAsRead(Long userId) {
    int readCount = notificationRepository.markAllAsReadByUserId(userId, LocalDateTime.now());

    return NotificationReadAllResponse.builder()
        .message("모든 알림이 읽음 처리되었습니다.")
        .readCount(readCount)
        .readAt(LocalDateTime.now())
        .build();
  }
}
