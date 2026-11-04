package com.easyrent.backend.domain.v1.contract.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 계약서 파일 버전 정보 (관리자 조회용) */
@Getter
@Setter
@NoArgsConstructor
public class ContractFileVersionResponse {

  private Integer versionNumber;

  /** 조회용 임시 URL (1시간 유효) */
  private String viewUrl;

  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ssXXX", timezone = "Asia/Seoul")
  private Date expiresAt;

  @Builder
  public ContractFileVersionResponse(Integer versionNumber, String viewUrl, Date expiresAt) {
    this.versionNumber = versionNumber;
    this.viewUrl = viewUrl;
    this.expiresAt = expiresAt;
  }
}
