package com.easyrent.backend.domain.v1.notification.scheduler;

import com.easyrent.backend.domain.v1.notification.entity.NotificationTemplate;
import com.easyrent.backend.domain.v1.notification.repository.NotificationTemplateRepository;
import com.easyrent.backend.global.scheduling.ClusterJobLock;
import jakarta.annotation.PostConstruct;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ScheduledFuture;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.support.CronTrigger;
import org.springframework.stereotype.Service;

/**
 * 동적 스케줄러 서비스
 *
 * <p>DB의 템플릿 정보를 기반으로 스케줄을 동적으로 등록/해제합니다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class DynamicSchedulerService {

  private final ClusterJobLock clusterJobLock;

  private final TaskScheduler taskScheduler;
  private final NotificationTemplateRepository templateRepository;
  private final CouponNotificationScheduler couponScheduler;

  /** 현재 실행 중인 스케줄 작업들 (템플릿 코드 -> ScheduledFuture) */
  private final Map<String, ScheduledFuture<?>> scheduledTasks = new HashMap<>();

  /** 애플리케이션 시작 시 모든 활성 템플릿의 스케줄 등록 */
  @PostConstruct
  public void initializeSchedules() {
    reloadAllSchedules();
  }

  /**
   * 모든 스케줄 재로드
   *
   * <p>기존 스케줄을 모두 취소하고 DB에서 활성화된 템플릿의 스케줄을 다시 등록합니다.
   */
  public void reloadAllSchedules() {
    // 기존 스케줄 모두 취소
    cancelAllSchedules();

    // 활성화된 템플릿 중 cron이 있는 것만 조회
    List<NotificationTemplate> templates =
        templateRepository.findAll().stream()
            .filter(t -> t.getIsActive() && t.getScheduleCron() != null)
            .toList();

    log.info("📋 활성 템플릿 {}개 발견", templates.size());

    // 각 템플릿에 대해 스케줄 등록
    for (NotificationTemplate template : templates) {
      registerSchedule(template);
    }
  }

  /**
   * 특정 템플릿의 스케줄 등록
   *
   * @param template 템플릿
   */
  public void registerSchedule(NotificationTemplate template) {
    if (template.getScheduleCron() == null || template.getScheduleCron().isBlank()) {
      log.warn("⚠️ 템플릿 {}에 cron 표현식이 없습니다", template.getTemplateCode());
      return;
    }

    try {
      // 기존 스케줄이 있으면 취소
      cancelSchedule(template.getTemplateCode());

      // 템플릿 코드에 따라 적절한 작업 선택
      Runnable job = getTaskForTemplate(template.getTemplateCode());
      if (job == null) {
        log.warn("⚠️ 템플릿 {}에 대한 작업을 찾을 수 없습니다", template.getTemplateCode());
        return;
      }

      String lockName = "template:" + template.getTemplateCode();
      Runnable task =
          () -> {
            if (clusterJobLock.acquire(lockName)) {
              job.run();
            }
          };

      // Cron 표현식으로 스케줄 등록
      CronTrigger cronTrigger = new CronTrigger(template.getScheduleCron());
      ScheduledFuture<?> scheduledTask = taskScheduler.schedule(task, cronTrigger);

      // 스케줄 저장
      scheduledTasks.put(template.getTemplateCode(), scheduledTask);

      log.info("✅ 스케줄 등록: {} (cron: {})", template.getTemplateCode(), template.getScheduleCron());

    } catch (Exception e) {
      log.error("❌ 스케줄 등록 실패: {} - {}", template.getTemplateCode(), e.getMessage());
    }
  }

  /**
   * 특정 템플릿의 스케줄 취소
   *
   * @param templateCode 템플릿 코드
   */
  public void cancelSchedule(String templateCode) {
    ScheduledFuture<?> scheduledTask = scheduledTasks.remove(templateCode);
    if (scheduledTask != null) {
      scheduledTask.cancel(false);
      log.info("🛑 스케줄 취소: {}", templateCode);
    }
  }

  /** 모든 스케줄 취소 */
  public void cancelAllSchedules() {
    scheduledTasks.forEach((code, task) -> task.cancel(false));
    scheduledTasks.clear();
    log.info("🛑 모든 스케줄 취소됨");
  }

  /**
   * 템플릿 코드에 해당하는 작업 반환
   *
   * @param templateCode 템플릿 코드
   * @return 실행할 작업
   */
  private Runnable getTaskForTemplate(String templateCode) {
    return switch (templateCode) {
      case "COUPON_EXPIRE_1DAY" -> couponScheduler::sendCouponExpireNotification;
      default -> null;
    };
  }

  /**
   * 현재 등록된 스케줄 개수 반환
   *
   * @return 스케줄 개수
   */
  public int getScheduledTaskCount() {
    return scheduledTasks.size();
  }
}
