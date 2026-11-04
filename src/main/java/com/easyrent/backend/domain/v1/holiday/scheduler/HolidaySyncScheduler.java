package com.easyrent.backend.domain.v1.holiday.scheduler;

import com.easyrent.backend.domain.v1.holiday.service.HolidaySyncService;
import com.easyrent.backend.global.scheduling.ClusterJobLock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 공휴일 동기화 스케줄러. 기동 직후 1회 + 매년 1월 1일 새벽에 올해·내년 공휴일을 동기화한다. */
@Slf4j
@Component
@RequiredArgsConstructor
public class HolidaySyncScheduler {

  private final ClusterJobLock clusterJobLock;

  private final HolidaySyncService holidaySyncService;

  /** 기동 시 동기화 여부. 테스트 등 외부 호출을 피하려면 false. */
  @Value("${holiday.sync.on-startup:true}")
  private boolean syncOnStartup;

  /** 애플리케이션 기동 직후 동기화. 외부 API 장애는 서비스에서 흡수(빈 목록)되어 기동을 막지 않는다. */
  @EventListener(ApplicationReadyEvent.class)
  public void onApplicationReady() {
    if (!syncOnStartup) {
      return;
    }
    try {
      holidaySyncService.syncUpcoming();
    } catch (Exception e) {
      log.warn("기동 시 공휴일 동기화 실패: {}", e.getMessage());
    }
  }

  /** 매년 1월 1일 04:00 동기화 (새 연도 공휴일 반영). */
  @Scheduled(cron = "0 0 4 1 1 *")
  public void syncYearly() {
    if (!clusterJobLock.acquire("holiday-sync")) {
      return;
    }
    holidaySyncService.syncUpcoming();
  }
}
