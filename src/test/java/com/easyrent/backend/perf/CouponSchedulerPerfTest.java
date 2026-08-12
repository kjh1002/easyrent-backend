package com.easyrent.backend.perf;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockingDetails;

import com.easyrent.backend.domain.v1.notification.entity.Notification;
import com.easyrent.backend.domain.v1.notification.scheduler.CouponNotificationScheduler;
import com.easyrent.backend.global.config.AsyncConfig;
import com.easyrent.backend.global.service.BatchPushResult;
import com.easyrent.backend.global.service.FcmService;
import jakarta.persistence.EntityManagerFactory;
import java.util.List;
import java.util.Set;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.util.StopWatch;

/**
 * 쿠폰 만료 알림 스케줄러 성능 측정 테스트 (FCM sendEach 배치 + 무효 토큰 정리 적용 후).
 *
 * <p>측정 모델:
 *
 * <ul>
 *   <li>이전 단계(@Async 단건): FCM 호출이 사용자 수만큼 발생 (10ms × 500 = 5,000ms를 N개 스레드로 병렬화)
 *   <li>현재 단계(배치): FCM 호출이 1회 (sendEach 500건 ≈ HTTP/2 multiplexing 으로 ~1ms/메시지)
 * </ul>
 *
 * <p>FCM mock은 메시지 수에 비례하는 지연(per-message 1ms)을 부여해 HTTP/2 multiplexing 후의 대략적인 처리 시간을 흉내낸다. 단건 모드의
 * 10ms/건 보다 훨씬 작아서, 배치의 처리량 이득이 측정값에 드러난다.
 *
 * <p>실행 전 준비 (perf용 도커/properties는 git 추적되지 않는 ../_test/에 위치):
 *
 * <pre>
 *   docker-compose -f ../_test/docker-compose.perf.yml up -d
 * </pre>
 *
 * <p>실행:
 *
 * <pre>
 *   ./gradlew test --tests CouponSchedulerPerfTest -i
 * </pre>
 */
@SpringBootTest
@ActiveProfiles("perf")
class CouponSchedulerPerfTest {

  /** 배치 메시지당 시뮬레이션 지연 (ms). sendEach는 HTTP/2 multiplexing으로 단건 대비 훨씬 빠름. */
  private static final long FCM_BATCH_PER_MESSAGE_LATENCY_MS = 1L;

  @Autowired private CouponNotificationScheduler scheduler;
  @Autowired private EntityManagerFactory emf;

  @Autowired
  @Qualifier(AsyncConfig.FCM_EXECUTOR)
  private ThreadPoolTaskExecutor fcmExecutor;

  // FCM 외부 호출 차단 — 실제 푸시 대신 sleep으로 네트워크 지연만 시뮬레이션
  @MockitoBean private FcmService fcmService;

  @Test
  void measureCouponExpireNotification() throws Exception {
    Statistics stats = emf.unwrap(SessionFactory.class).getStatistics();
    stats.setStatisticsEnabled(true);

    // FCM 배치 mock: 메시지 수 × 1ms 지연 + 모든 메시지 성공으로 가정 (무효 토큰 없음)
    doAnswer(
            invocation -> {
              List<Notification> notifications = invocation.getArgument(0);
              int n = notifications.size();
              Thread.sleep(n * FCM_BATCH_PER_MESSAGE_LATENCY_MS);
              return new BatchPushResult(n, 0, Set.of(), List.of());
            })
        .when(fcmService)
        .sendBatchPushNotification(any());

    // === 워밍업 1회 ===
    scheduler.sendCouponExpireNotification();
    awaitFcmExecutorIdle();
    stats.clear();
    org.mockito.Mockito.clearInvocations(fcmService);

    Runtime rt = Runtime.getRuntime();
    System.gc();
    Thread.sleep(200);
    long memBefore = rt.totalMemory() - rt.freeMemory();

    // === 본 측정 ===
    StopWatch sw = new StopWatch("CouponNotificationScheduler");

    sw.start("scheduler-thread");
    scheduler.sendCouponExpireNotification();
    sw.stop();
    long schedulerWallMs = sw.getLastTaskTimeMillis();

    sw.start("await-async-fcm");
    awaitFcmExecutorIdle();
    sw.stop();
    long awaitWallMs = sw.getLastTaskTimeMillis();

    long memAfter = rt.totalMemory() - rt.freeMemory();

    long batchCalls =
        mockingDetails(fcmService).getInvocations().stream()
            .filter(i -> "sendBatchPushNotification".equals(i.getMethod().getName()))
            .count();
    long totalMessagesSent =
        mockingDetails(fcmService).getInvocations().stream()
            .filter(i -> "sendBatchPushNotification".equals(i.getMethod().getName()))
            .mapToLong(
                i -> {
                  @SuppressWarnings("unchecked")
                  List<Notification> list = (List<Notification>) i.getArgument(0);
                  return list.size();
                })
            .sum();
    long singleCalls =
        mockingDetails(fcmService).getInvocations().stream()
            .filter(i -> "sendPushNotification".equals(i.getMethod().getName()))
            .count();

    String divider = "=".repeat(60);
    System.out.println();
    System.out.println(divider);
    System.out.println("📊 CouponNotificationScheduler 성능 측정 결과 (배치 적용 후)");
    System.out.println(divider);
    System.out.printf("⏱  스케줄러 스레드 시간 : %,d ms (FCM 대기 없음)%n", schedulerWallMs);
    System.out.printf("⌛  async 완료 대기 시간 : %,d ms%n", awaitWallMs);
    System.out.printf("⏱  전체 wall-clock    : %,d ms%n", schedulerWallMs + awaitWallMs);
    System.out.printf("🗃  JDBC Statement 수 : %,d%n", stats.getPrepareStatementCount());
    System.out.printf("🔁 트랜잭션 수        : %,d%n", stats.getTransactionCount());
    System.out.printf("📥 엔티티 로드 수     : %,d%n", stats.getEntityLoadCount());
    System.out.printf(
        "📤 FCM 배치 호출 수   : %,d (총 %,d개 메시지, 지연 %dms/메시지)%n",
        batchCalls, totalMessagesSent, FCM_BATCH_PER_MESSAGE_LATENCY_MS);
    System.out.printf("📤 FCM 단건 호출 수   : %,d (배치 경로 사용 시 0이어야 함)%n", singleCalls);
    System.out.printf("🧠 메모리 증가        : %,d KB%n", (memAfter - memBefore) / 1024);
    System.out.println(divider);
    System.out.println();
  }

  private void awaitFcmExecutorIdle() throws InterruptedException {
    long deadline = System.currentTimeMillis() + 30_000L;
    while (System.currentTimeMillis() < deadline) {
      int active = fcmExecutor.getActiveCount();
      int queued = fcmExecutor.getThreadPoolExecutor().getQueue().size();
      if (active == 0 && queued == 0) {
        return;
      }
      Thread.sleep(20);
    }
    throw new IllegalStateException("FCM async executor did not drain within timeout");
  }
}
