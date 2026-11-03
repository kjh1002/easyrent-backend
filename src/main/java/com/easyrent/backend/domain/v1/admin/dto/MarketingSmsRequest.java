package com.easyrent.backend.domain.v1.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Data;

/** 관리자 광고 문자(LMS) 발송 요청. "(광고)" 표기와 무료 수신거부 번호는 서버가 자동으로 붙인다. */
@Data
public class MarketingSmsRequest {

  /** LMS 제목 (40바이트 — 한글 약 20자). */
  @NotBlank(message = "제목은 필수입니다")
  @Size(max = 20, message = "제목은 20자 이하여야 합니다")
  private String subject;

  /** 본문. LMS 2,000바이트에서 광고 표기·수신거부 문구 몫을 뺀 길이. */
  @NotBlank(message = "본문은 필수입니다")
  @Size(max = 950, message = "본문은 950자 이하여야 합니다")
  private String message;

  /** true 면 광고성 수신 동의자 전체에게 보낸다. 실수로 전원 발송되지 않도록 명시해야만 전체 발송한다. */
  private boolean sendToAll;

  /** 대상 회원 코드 목록 (sendToAll=false 일 때 필수). 동의하지 않은 회원은 목록에 있어도 제외된다. */
  private List<String> targetMemberCodes;
}
