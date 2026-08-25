package com.easyrent.backend.domain.v1.contract.dto.response;

import com.easyrent.backend.domain.v1.contract.entity.AnalysisJob;
import com.easyrent.backend.domain.v1.contract.entity.AnalysisJobStatus;
import com.fasterxml.jackson.annotation.JsonInclude;

/** 비동기 분석 잡 조회 응답. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AnalysisJobResponse(
    String jobId,
    AnalysisJobStatus status,
    String fileType,
    String fileName,
    Boolean success,
    String failReason) {

  public static AnalysisJobResponse from(AnalysisJob job) {
    return new AnalysisJobResponse(
        job.jobId(), job.status(), job.fileType(), job.fileName(), job.success(), job.failReason());
  }
}
