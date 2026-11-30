package com.easyrent.backend;

import com.easyrent.backend.global.alert.StartupFailureAlert;
import com.easyrent.backend.global.config.KmsPreflight;
import java.util.Arrays;
import java.util.TimeZone;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.scheduling.annotation.EnableScheduling;

/** 이지렌트 월세 결제 서비스 메인 애플리케이션 */
@SpringBootApplication
@EnableJpaAuditing
@EnableScheduling
public class BackendApplication {

  public static void main(String[] args) {
    TimeZone.setDefault(TimeZone.getTimeZone("Asia/Seoul"));
    if (Arrays.asList(args).contains(KmsPreflight.FLAG)) {
      System.exit(KmsPreflight.run());
    }
    try {
      SpringApplication.run(BackendApplication.class, args);
      StartupFailureAlert.clear();
    } catch (RuntimeException | Error e) {
      StartupFailureAlert.send(e);
      throw e;
    }
  }
}
