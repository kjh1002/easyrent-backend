package com.easyrent.backend.domain.v1.notification.alimtalk;

import com.easyrent.backend.global.alert.AlertLevel;
import com.easyrent.backend.global.alert.SlackNotifier;
import com.solapi.sdk.SolapiClient;
import com.solapi.sdk.message.model.Message;
import com.solapi.sdk.message.model.kakao.KakaoOption;
import com.solapi.sdk.message.service.DefaultMessageService;
import jakarta.annotation.PostConstruct;
import java.util.EnumMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * Solapi 기반 카카오 알림톡 발송 구현체. SMS 발송({@link
 * com.easyrent.backend.domain.v1.auth.service.SolapiSmsSender})과 동일한 Solapi 계정/발신번호를 쓰되, 메시지에
 * {@link KakaoOption}(발신프로필 pfId + 사전 심사 templateId + 치환 변수)을 붙여 알림톡으로 전송한다.
 *
 * <p>대체문자(알림톡 실패 시 SMS/LMS 대체발송) 사용 여부·내용은 Solapi 템플릿(콘솔) 설정이 관장한다. 따라서 발송 시 별도 대체문자 본문을 싣지 않는다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class AlimTalkSender {

  private final SlackNotifier slackNotifier;

  @Value("${solapi.api-key:}")
  private String apiKey;

  @Value("${solapi.api-secret:}")
  private String apiSecret;

  /** Solapi 계정에 등록된 발신번호 (01012345678 형식) — SMS 발송과 공유. */
  @Value("${solapi.sender-number:}")
  private String senderNumber;

  /** 알림톡 발송 토글. 발신프로필/템플릿 심사 완료 전까지는 false 권장. */
  @Value("${solapi.alimtalk.enabled:false}")
  private boolean enabled;

  /** 카카오 비즈니스 채널 발신프로필 ID (Solapi 콘솔 발급). */
  @Value("${solapi.alimtalk.pf-id:}")
  private String pfId;

  @Value("${solapi.alimtalk.template.remind-d3:}")
  private String tplRemindD3;

  @Value("${solapi.alimtalk.template.remind-d1:}")
  private String tplRemindRecommended;

  @Value("${solapi.alimtalk.template.remind-due:}")
  private String tplRemindDue;

  @Value("${solapi.alimtalk.template.due-paid:}")
  private String tplDuePaid;

  @Value("${solapi.alimtalk.template.payment-complete:}")
  private String tplPaymentComplete;

  @Value("${solapi.alimtalk.template.payment-fail:}")
  private String tplPaymentFail;

  @Value("${solapi.alimtalk.template.transfer-complete:}")
  private String tplTransferComplete;

  @Value("${solapi.alimtalk.template.transfer-failed:}")
  private String tplTransferFailed;

  @Value("${solapi.alimtalk.template.payment-cancelled:}")
  private String tplPaymentCancelled;

  @Value("${solapi.alimtalk.template.landlord-account:}")
  private String tplLandlordAccount;

  private final Map<AlimTalkType, String> templateIds = new EnumMap<>(AlimTalkType.class);

  @PostConstruct
  void initTemplateIds() {
    templateIds.put(AlimTalkType.PAYMENT_REMIND_D3, tplRemindD3);
    templateIds.put(AlimTalkType.PAYMENT_REMIND_RECOMMENDED, tplRemindRecommended);
    templateIds.put(AlimTalkType.PAYMENT_REMIND_DUE, tplRemindDue);
    templateIds.put(AlimTalkType.PAYMENT_DUE_PAID, tplDuePaid);
    templateIds.put(AlimTalkType.PAYMENT_COMPLETE, tplPaymentComplete);
    templateIds.put(AlimTalkType.PAYMENT_FAIL, tplPaymentFail);
    templateIds.put(AlimTalkType.TRANSFER_COMPLETE, tplTransferComplete);
    templateIds.put(AlimTalkType.TRANSFER_FAILED, tplTransferFailed);
    templateIds.put(AlimTalkType.PAYMENT_CANCELLED, tplPaymentCancelled);
    templateIds.put(AlimTalkType.LANDLORD_ACCOUNT, tplLandlordAccount);
  }

  /**
   * 알림톡 1건 발송. 실패 시 예외를 던지지 않고 로그만 남긴다(알림 누락이 거래 트랜잭션을 막지 않도록 — 호출은 커밋 후 비동기 경로에서 이뤄짐).
   *
   * <p>대체문자는 Solapi 템플릿 설정을 따르므로 여기서는 지정하지 않는다.
   *
   * @param phone 수신 휴대폰 번호
   * @param type 알림톡 유형(템플릿 매핑)
   * @param variables 템플릿 치환 변수 (키는 {@code "#{고객명}"} 형식)
   */
  public void send(String phone, AlimTalkType type, Map<String, String> variables) {
    String templateId = templateIds.get(type);
    if (!enabled
        || !StringUtils.hasText(apiKey)
        || !StringUtils.hasText(apiSecret)
        || !StringUtils.hasText(pfId)
        || !StringUtils.hasText(templateId)) {
      log.warn("알림톡 비활성/미설정 — 발송 생략. type={}, phone={}", type, maskPhone(phone));
      return;
    }
    if (!StringUtils.hasText(senderNumber)) {
      log.error("알림톡 발신번호 미설정 — 발송 불가. type={}", type);
      return;
    }

    try {
      DefaultMessageService messageService =
          SolapiClient.INSTANCE.createInstance(apiKey, apiSecret);

      Message message = new Message();
      message.setFrom(senderNumber);
      message.setTo(phone.replaceAll("[^0-9]", ""));

      KakaoOption kakaoOption = new KakaoOption();
      kakaoOption.setPfId(pfId);
      kakaoOption.setTemplateId(templateId);
      kakaoOption.setVariables(variables);
      message.setKakaoOptions(kakaoOption);

      messageService.send(message);
      log.info("알림톡 발송 완료. type={}, to={}", type, maskPhone(phone));
    } catch (Exception e) {
      log.error("알림톡 발송 실패. type={}, to={}", type, maskPhone(phone), e);
      notifyAlimTalkFailure(type, e);
    }
  }

  /**
   * 알림톡 발송 실패 알림. 결제 리마인드가 안 나가면 연체로 이어지므로 EXTERNAL 로 인지만 시킨다.
   *
   * <p><b>수신번호는 마스킹본조차 싣지 않는다</b> — 채널에 전화번호 조각이 남을 이유가 없다. 템플릿 유형과 예외 종류만 보낸다.
   */
  private void notifyAlimTalkFailure(AlimTalkType type, Exception e) {
    try {
      slackNotifier.send(
          AlertLevel.EXTERNAL,
          "외부 서비스 실패 — 카카오 알림톡",
          "알림톡 발송이 실패했습니다. 템플릿=" + type + ", 예외=" + e.getClass().getSimpleName(),
          Map.of("서비스", "solapi-alimtalk", "템플릿", String.valueOf(type)),
          "external:alimtalk:" + type);
    } catch (Exception ignored) {
      // 알림 실패가 발송 흐름을 바꾸면 안 된다.
    }
  }

  private String maskPhone(String phone) {
    if (phone == null || phone.length() < 8) {
      return "***";
    }
    return phone.substring(0, 3) + "-****-" + phone.substring(phone.length() - 4);
  }
}
