package com.easyrent.backend.domain.v1.notification.alimtalk;

/**
 * 카카오 알림톡 발송 유형. 각 유형은 Solapi 에 사전 등록·심사된 템플릿 1개와 매핑된다 (templateId 는 {@code
 * solapi.alimtalk.template.*} 프로퍼티로 주입).
 *
 * <p>스펙 ID 대응: PAYMENT_REMIND_D3=A1, PAYMENT_REMIND_RECOMMENDED=A2, PAYMENT_REMIND_DUE=A3,
 * PAYMENT_DUE_PAID=A4, PAYMENT_COMPLETE=B1, PAYMENT_FAIL=B2, TRANSFER_COMPLETE=C1,
 * PAYMENT_CANCELLED=D1+D2(취소·환불 통합), LANDLORD_ACCOUNT=E1.
 */
public enum AlimTalkType {
  PAYMENT_REMIND_D3,
  PAYMENT_REMIND_RECOMMENDED,
  PAYMENT_REMIND_DUE,
  PAYMENT_DUE_PAID,
  PAYMENT_COMPLETE,
  PAYMENT_FAIL,
  TRANSFER_COMPLETE,
  TRANSFER_FAILED,
  PAYMENT_CANCELLED,
  LANDLORD_ACCOUNT
}
