package com.easyrent.backend.domain.v1.user.scheduler;

import com.easyrent.backend.domain.v1.user.service.MarketingConsentService;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 광고성 수신 동의 2년 재확인 안내. 매일 오전 10시 (야간 광고성 정보 전송 제한 회피). */
@Component
@RequiredArgsConstructor
public class MarketingConsentScheduler {

  private final MarketingConsentService marketingConsentService;

  @Scheduled(cron = "0 0 10 * * *")
  public void runDaily() {
    marketingConsentService.sendReconfirmNotices();
  }
}
