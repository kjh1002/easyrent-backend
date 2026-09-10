package com.easyrent.backend.domain.v1.payment.dto.bigs;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import lombok.Builder;
import lombok.Getter;

/**
 * 빅스페이먼츠 이체 등록 요청의 transfers[] 항목.
 *
 * <p>reservedTransferAt 은 예약 이체 등록 API 에서만 사용한다(yyyy-MM-ddTHH:mm:ss). 즉시(다중) 이체 등록에서는 null 로 두면
 * 직렬화에서 빠진다.
 */
@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class BigsTransferItem {

  /** 이체 금액 — 정수 12자리 이하, 0보다 커야 한다. */
  private final BigDecimal amount;

  /** 수취 은행 코드 — 3자리 숫자. */
  private final String bankCode;

  /** 수취 계좌 번호 — 1~14자리 숫자(하이픈 제거). */
  private final String accountNumber;

  /** 예금주명 — 30자 이하. */
  private final String accountHolder;

  /** 가맹점/영업점명 — 선택, 50자 이하. */
  private final String merchantName;

  /** 입금통장 적요(수취인 통장 표시) — 선택, 10자 이하. */
  private final String receiverContent;

  /** 테넌트 내부 관리용 비고 — 선택. 웹훅에서 그대로 돌아오므로 결제 orderId 를 넣어 매칭에 쓴다. */
  private final String clientNote;

  /** 예약 이체 실행 일시 — 예약 이체 등록에서만 필수. */
  private final String reservedTransferAt;
}
