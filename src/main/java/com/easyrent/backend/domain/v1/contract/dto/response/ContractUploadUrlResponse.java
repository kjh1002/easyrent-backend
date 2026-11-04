package com.easyrent.backend.domain.v1.contract.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 계약서 업로드용 Presigned URL 발급 응답 */
@Getter
@Setter
@NoArgsConstructor
public class ContractUploadUrlResponse {

  /** 클라이언트가 PUT으로 파일 업로드할 URL */
  private String uploadUrl;

  /** 업로드 완료 후 계약 생성 시 contractFileUrl로 사용할 URL */
  private String fileUrl;

  /** 미리보기/표시용 읽기 Presigned URL (비공개 버킷에서 GET 가능, uploadUrl과 동일 만료) */
  private String viewUrl;

  /** OCI Object Storage 객체 키 (표시용) */
  private String objectName;

  /** Presigned URL 만료 시각 */
  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ssXXX", timezone = "Asia/Seoul")
  private Date expiresAt;

  @Builder
  public ContractUploadUrlResponse(
      String uploadUrl, String fileUrl, String viewUrl, String objectName, Date expiresAt) {
    this.uploadUrl = uploadUrl;
    this.fileUrl = fileUrl;
    this.viewUrl = viewUrl;
    this.objectName = objectName;
    this.expiresAt = expiresAt;
  }
}
