package com.easyrent.backend.domain.v1.payment.dto.bigs;

import java.util.List;
import lombok.Builder;
import lombok.Getter;

/** 빅스페이먼츠 다중/예약 이체 등록 요청. firmBankId 는 요청 최상위에 한 번만 전달한다(전 항목 공통 적용). */
@Getter
@Builder
public class BigsTransferRegisterRequest {

  /** 연동 시 제공된 펌뱅킹 ID. */
  private final String firmBankId;

  /** 연동 시 제공/협의된 이체 요청 사용자 ID. */
  private final String userId;

  /** 이체 요청 목록 — 1~1000건. */
  private final List<BigsTransferItem> transfers;
}
