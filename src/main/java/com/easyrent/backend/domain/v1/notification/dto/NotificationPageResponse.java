package com.easyrent.backend.domain.v1.notification.dto;

import java.util.List;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class NotificationPageResponse {

  private List<NotificationListResponse> notifications;
  private long unreadCount;
  private int totalPages;
  private long totalElements;
  private int currentPage;

  @Builder
  public NotificationPageResponse(
      List<NotificationListResponse> notifications,
      long unreadCount,
      int totalPages,
      long totalElements,
      int currentPage) {
    this.notifications = notifications;
    this.unreadCount = unreadCount;
    this.totalPages = totalPages;
    this.totalElements = totalElements;
    this.currentPage = currentPage;
  }
}
