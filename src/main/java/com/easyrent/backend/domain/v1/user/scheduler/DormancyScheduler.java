package com.easyrent.backend.domain.v1.user.scheduler;

import com.easyrent.backend.domain.v1.user.service.DormancyService;
import com.easyrent.backend.global.scheduling.ClusterJobLock;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 휴면계정 자동화 스케줄러. 매일 새벽 4시 실행.
 *
 * <ol>
 *   <li>휴면 예정 안내 발송 (335일 미접속, 통지 의무)
 *   <li>휴면 전환 (365일 미접속, status=DORMANT)
 * </ol>
 *
 * <p>순서: 통지를 먼저, 전환을 나중. 같은 사용자가 한 번의 사이클에서 통지 후 전환되지는 않음 (통지 조건은 335일, 전환은 365일이라 30일 간격이 벌어져 있음).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DormancyScheduler {

  private final ClusterJobLock clusterJobLock;

  private final DormancyService dormancyService;

  @Scheduled(cron = "0 0 4 * * *")
  public void runDaily() {
    if (!clusterJobLock.acquire("dormancy")) {
      return;
    }
    log.info("[DormancyScheduler] 시작");
    int notified = dormancyService.sendDormancyNotices();
    int converted = dormancyService.convertToDormant();
    log.info("[DormancyScheduler] 완료 notice={} convert={}", notified, converted);
  }
}
