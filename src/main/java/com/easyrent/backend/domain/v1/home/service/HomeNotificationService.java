package com.easyrent.backend.domain.v1.home.service;

import com.easyrent.backend.domain.v1.home.dto.NotificationResponse;
import com.easyrent.backend.domain.v1.home.entity.HomeNotification;
import com.easyrent.backend.domain.v1.home.repository.HomeNotificationRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class HomeNotificationService {

  private final HomeNotificationRepository homeNotificationRepository;

  /** 활성화된 공지 목록 조회 */
  public List<NotificationResponse> getActiveNotifications() {
    List<HomeNotification> notifications =
        homeNotificationRepository.findByIsActiveTrueOrderByDisplayOrderAsc();
    return notifications.stream()
        .map(
            n ->
                new NotificationResponse(
                    n.getId(), n.getIconUrl(), n.getLabel(), n.getTitle(), n.getDescription()))
        .toList();
  }
}
