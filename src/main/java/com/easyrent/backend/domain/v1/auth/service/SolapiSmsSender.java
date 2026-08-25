package com.easyrent.backend.domain.v1.auth.service;

import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.solapi.sdk.SolapiClient;
import com.solapi.sdk.message.exception.SolapiMessageNotReceivedException;
import com.solapi.sdk.message.model.Message;
import com.solapi.sdk.message.service.DefaultMessageService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * Solapi 기반 SMS 발송 구현체.
 *
 * <p>실무에서는 API Key/Secret/발신번호를 Git에 커밋하지 않고 서버 환경변수 또는 별도 properties에서 관리한다. 이 클래스는 {@code
 * solapi.*} 프로퍼티를 통해 주입받아 사용한다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SolapiSmsSender implements SmsSender {

  @Value("${solapi.api-key:}")
  private String apiKey;

  @Value("${solapi.api-secret:}")
  private String apiSecret;

  /** Solapi 계정에 등록된 발신번호 (01012345678 형식) */
  @Value("${solapi.sender-number:}")
  private String senderNumber;

  /**
   * 로컬에서 실제 문자 발송을 끄고 싶을 때 사용할 플래그. (예: solapi.enabled=false)
   *
   * <p>기본값은 true.
   */
  @Value("${solapi.enabled:true}")
  private boolean enabled;

  @Override
  public void sendVerificationCode(String phone, String code) {
    // 설정이 비어 있으면 실제 발송 대신 로그만 남기고 종료 (로컬 개발용)
    if (!enabled || !StringUtils.hasText(apiKey) || !StringUtils.hasText(apiSecret)) {
      log.warn(
          "Solapi SMS disabled or not configured. Skip sending. phone={}, code={}",
          maskPhone(phone),
          code);
      return;
    }
    if (!StringUtils.hasText(senderNumber)) {
      log.error("Solapi sender number is not configured. Cannot send SMS.");
      throw new CustomException(ErrorCode.SMS_SEND_FAILED);
    }

    try {
      DefaultMessageService messageService =
          SolapiClient.INSTANCE.createInstance(apiKey, apiSecret);

      String text = String.format("[이지렌트] 인증번호 %s (5분 이내 입력)", code);

      Message message = new Message();
      // Solapi 규칙: 01012345678 형식, 하이픈/공백 없이
      message.setFrom(senderNumber);
      message.setTo(phone);
      message.setText(text);

      messageService.send(message);
      log.info("SMS sent via Solapi to {}", maskPhone(phone));
    } catch (SolapiMessageNotReceivedException e) {
      log.warn(
          "Solapi SMS not delivered. failedList={}, msg={}",
          e.getFailedMessageList(),
          e.getMessage());
      throw new CustomException(ErrorCode.SMS_SEND_FAILED);
    } catch (Exception e) {
      log.error("Solapi SMS send error", e);
      throw new CustomException(ErrorCode.SMS_SEND_FAILED);
    }
  }

  private String maskPhone(String phone) {
    if (phone == null || phone.length() < 8) {
      return "***";
    }
    return phone.substring(0, 3) + "-****-" + phone.substring(phone.length() - 4);
  }
}
