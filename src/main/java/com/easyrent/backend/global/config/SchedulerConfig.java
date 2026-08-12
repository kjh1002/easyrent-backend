package com.easyrent.backend.global.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/** 스케줄러 설정 */
@Configuration
@EnableScheduling
public class SchedulerConfig {

  /**
   * 동적 스케줄러용 TaskScheduler 빈 생성
   *
   * @return TaskScheduler
   */
  @Bean
  public TaskScheduler taskScheduler() {
    ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
    scheduler.setPoolSize(10); // 동시 실행 가능한 스케줄 작업 수
    scheduler.setThreadNamePrefix("dynamic-scheduler-");
    scheduler.initialize();
    return scheduler;
  }
}
