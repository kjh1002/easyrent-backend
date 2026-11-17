package com.easyrent.backend.domain.v1.payment.dto.bigs;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import lombok.Builder;
import lombok.Getter;

/** 빅스페이먼츠 다중/예약 이체 등록 요청. disbursementAccountId 는 요청 최상위에 한 번만 전달한다(전 항목 공통 적용). */
@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class BigsTransferRegisterRequest {

  /** 연동 시 제공된 출금 지급계좌 ID(은행 계좌번호 아님). 예약 이체 등록에서는 필수. */
  private final Long disbursementAccountId;

  private final String firmBankId;

  /** API Key 와 같은 테넌트 소속의 활성 TA 사용자 ID. */
  private final String userId;

  /** 이체 요청 목록 — 1~1000건. */
  private final List<BigsTransferItem> transfers;
}
