package com.zette.backend.domain.v1.payment.dto.request;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * PG사 임대인 송금 완료 webhook 페이로드.
 *
 * <p>결제 구조: 사이트 → PG → 임대인 송금. PG가 임대인에게 정산(송금)을 완료하면 이 webhook 으로 통지하고, 우리는 해당 결제를 송금
 * 완료(transferredAt 세팅) + 계약 PAID 로 전이한다. 이 시점 이후 결제는 관리자도 취소 불가.
 *
 * <p>식별자: orderId(우리 주문번호)를 우선 사용하고, 없으면 pgTransactionId(PG 거래번호)로 결제를 찾는다.
 */
@Getter
@Setter
@NoArgsConstructor
public class PaymentTransferWebhookRequest {

  /** 우리 주문번호 (결제 prepare 시 발급). 우선 식별자. */
  private String orderId;

  /** PG 거래번호. orderId 가 없을 때 보조 식별자. */
  private String pgTransactionId;

  /** PG가 통지한 송금 상태 (예: "TRANSFERRED" / "DONE"). 검증/로깅용. */
  private String status;

  /** PG가 통지한 송금 완료 시각 (ISO-8601, 선택). 없으면 수신 시각 사용. */
  private String transferredAt;
}
