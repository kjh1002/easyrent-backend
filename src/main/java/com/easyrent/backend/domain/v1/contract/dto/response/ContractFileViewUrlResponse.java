package com.easyrent.backend.domain.v1.contract.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 계약서 이미지 조회용 임시 URL 응답 */
@Getter
@Setter
@NoArgsConstructor
public class ContractFileViewUrlResponse {

  /** 브라우저/앱에서 이미지 조회 가능한 임시 URL (1시간 유효) */
  private String viewUrl;

  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ssXXX", timezone = "Asia/Seoul")
  private Date expiresAt;

  @Builder
  public ContractFileViewUrlResponse(String viewUrl, Date expiresAt) {
    this.viewUrl = viewUrl;
    this.expiresAt = expiresAt;
  }
}
