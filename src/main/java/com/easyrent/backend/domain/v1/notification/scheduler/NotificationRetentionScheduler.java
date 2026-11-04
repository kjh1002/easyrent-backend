package com.easyrent.backend.domain.v1.notification.scheduler;

import com.easyrent.backend.domain.v1.notification.repository.NotificationRepository;
import com.easyrent.backend.domain.v1.notification.service.NotificationQueryService;
import com.easyrent.backend.global.scheduling.ClusterJobLock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationRetentionScheduler {

  private final ClusterJobLock clusterJobLock;

  private final NotificationRepository notificationRepository;

  @Scheduled(cron = "${notification.retention.cron:0 40 4 * * *}")
  @Transactional
  public void purgeExpired() {
    if (!clusterJobLock.acquire("notification-retention")) {
      return;
    }
    int deleted =
        notificationRepository.deleteOlderThan(
            LocalDateTime.now().minusDays(NotificationQueryService.RETENTION_DAYS));
    log.info(
        "[NotificationRetentionScheduler] {}일 경과 알림 삭제={}건",
        NotificationQueryService.RETENTION_DAYS,
        deleted);
  }
}
