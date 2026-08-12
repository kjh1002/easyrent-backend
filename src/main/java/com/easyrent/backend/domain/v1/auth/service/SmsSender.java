package com.easyrent.backend.domain.v1.auth.service;

/**
 * SMS 발송 추상화 - 구현체에서 Solapi 등 외부 SMS 서비스를 호출.
 *
 * <p>비즈니스 로직(SmsService)은 코드 생성/검증과 Redis, verifyToken만 책임지고, 실제 문자 발송은 이 인터페이스를 통해 위임한다.
 */
public interface SmsSender {

  /**
   * 인증번호 발송.
   *
   * @param phone 수신자 전화번호 (숫자만, 01012345678 형식)
   * @param code 6자리 인증번호
   */
  void sendVerificationCode(String phone, String code);
}
