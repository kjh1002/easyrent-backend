package com.easyrent.backend.domain.v1.notification.sms;

import com.easyrent.backend.global.alert.AlertLevel;
import com.easyrent.backend.global.alert.SlackNotifier;
import com.easyrent.backend.global.config.AsyncConfig;
import com.solapi.sdk.SolapiClient;
import com.solapi.sdk.message.dto.response.MultipleDetailMessageSentResponse;
import com.solapi.sdk.message.model.Message;
import com.solapi.sdk.message.model.MessageType;
import com.solapi.sdk.message.service.DefaultMessageService;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Solapi 기반 광고 LMS 대량 발송. 인증·결제 문자와 다른 광고 전용 발신번호를 쓴다 — 수신자가 광고 번호를 차단해도 거래 문자는 받도록.
 *
 * <p>본문 앞 "(광고)" 와 끝의 무료 수신거부 번호는 {@link #buildText} 가 강제로 붙인다 (정보통신망법 제50조 제4항).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MarketingSmsSender {

  /** Solapi 1회 요청 상한(10,000건)보다 작게 끊어 한 묶음 실패의 영향 범위를 줄인다. */
  static final int CHUNK_SIZE = 1000;

  static final String AD_PREFIX = "(광고)이지렌트";

  private final SlackNotifier slackNotifier;

  @Value("${solapi.api-key:}")
  private String apiKey;

  @Value("${solapi.api-secret:}")
  private String apiSecret;

  @Value("${solapi.enabled:true}")
  private boolean enabled;

  @Value("${solapi.marketing.sender-number:}")
  private String senderNumber;

  @Value("${solapi.marketing.opt-out-number:}")
  private String optOutNumber;

  /** 발신번호·수신거부 번호가 모두 있어야 광고 문자를 보낼 수 있다. */
  public boolean isConfigured() {
    return StringUtils.hasText(senderNumber) && StringUtils.hasText(optOutNumber);
  }

  public String buildText(String body) {
    return buildText(body, optOutNumber);
  }

  static String buildText(String body, String optOutNumber) {
    return AD_PREFIX + "\n" + body.strip() + "\n\n무료수신거부 " + optOutNumber;
  }

  /** 광고 LMS 일괄 발송. 묶음 단위로 실패해도 나머지 묶음은 계속 보낸다. */
  @Async(AsyncConfig.ALIMTALK_EXECUTOR)
  public void sendAll(List<String> phones, String subject, String text) {
    if (!enabled || !StringUtils.hasText(apiKey) || !StringUtils.hasText(apiSecret)) {
      log.warn("Solapi 비활성/미설정 — 광고 문자 발송 생략. 대상={}건", phones.size());
      return;
    }
    DefaultMessageService messageService = SolapiClient.INSTANCE.createInstance(apiKey, apiSecret);

    int requested = 0;
    int failed = 0;
    for (int from = 0; from < phones.size(); from += CHUNK_SIZE) {
      List<String> chunk = phones.subList(from, Math.min(from + CHUNK_SIZE, phones.size()));
      List<Message> messages = new ArrayList<>(chunk.size());
      for (String phone : chunk) {
        Message message = new Message();
        message.setType(MessageType.LMS);
        message.setFrom(senderNumber);
        message.setTo(phone.replaceAll("[^0-9]", ""));
        message.setSubject(subject);
        message.setText(text);
        messages.add(message);
      }
      try {
        MultipleDetailMessageSentResponse res = messageService.send(messages);
        int chunkFailed =
            res.getFailedMessageList() == null ? 0 : res.getFailedMessageList().size();
        requested += chunk.size() - chunkFailed;
        failed += chunkFailed;
      } catch (Exception e) {
        failed += chunk.size();
        log.error("광고 문자 묶음 발송 실패. 묶음={}건", chunk.size(), e);
      }
    }
    log.info("광고 문자 발송 요청 완료. 성공={}건, 실패={}건", requested, failed);
    if (failed > 0) {
      notifyFailure(requested, failed);
    }
  }

  private void notifyFailure(int requested, int failed) {
    try {
      slackNotifier.send(
          AlertLevel.EXTERNAL,
          "외부 서비스 실패 — 광고 문자",
          "광고 문자 일부가 발송되지 않았습니다. 성공=" + requested + "건, 실패=" + failed + "건",
          Map.of("서비스", "solapi-marketing-sms"),
          "external:marketing-sms");
    } catch (Exception ignored) {
      // 알림 실패가 발송 흐름을 바꾸면 안 된다.
    }
  }
}
