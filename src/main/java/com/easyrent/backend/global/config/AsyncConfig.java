package com.easyrent.backend.global.config;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/** 비동기 실행 설정 (FCM 푸시를 트랜잭션 밖에서 비동기로 보내기 위한 전용 풀) */
@Configuration
@EnableAsync
public class AsyncConfig {

  public static final String FCM_EXECUTOR = "fcmTaskExecutor";

  public static final String ALIMTALK_EXECUTOR = "alimTalkTaskExecutor";

  @Bean(name = FCM_EXECUTOR)
  public Executor fcmTaskExecutor() {
    ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(8);
    executor.setMaxPoolSize(16);
    executor.setQueueCapacity(1000);
    executor.setThreadNamePrefix("fcm-async-");
    // 풀/큐 포화 시 호출 스레드가 직접 실행 — 알림 누락 방지
    executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
    executor.initialize();
    return executor;
  }

  @Bean(name = ALIMTALK_EXECUTOR)
  public Executor alimTalkTaskExecutor() {
    ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
    executor.setCorePoolSize(4);
    executor.setMaxPoolSize(8);
    executor.setQueueCapacity(1000);
    executor.setThreadNamePrefix("alimtalk-async-");
    // 풀/큐 포화 시 호출 스레드가 직접 실행 — 알림 누락 방지
    executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
    executor.initialize();
    return executor;
  }
}
