package com.easyrent.backend.domain.v1.contract.entity;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;

/** Redis 에 직렬화되어 저장되는 잡 상태 스냅샷. */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record AnalysisJob(
    String jobId,
    Long userId,
    String fileType,
    String fileName,
    AnalysisJobStatus status,
    Boolean success,
    String failReason,
    int attempts,
    Instant createdAt,
    Instant updatedAt) {

  public AnalysisJob withStatus(AnalysisJobStatus newStatus) {
    return new AnalysisJob(
        jobId,
        userId,
        fileType,
        fileName,
        newStatus,
        success,
        failReason,
        attempts,
        createdAt,
        Instant.now());
  }

  public AnalysisJob withAttempts(int newAttempts) {
    return new AnalysisJob(
        jobId,
        userId,
        fileType,
        fileName,
        status,
        success,
        failReason,
        newAttempts,
        createdAt,
        Instant.now());
  }

  public AnalysisJob asDone(boolean ok, String reason) {
    return new AnalysisJob(
        jobId,
        userId,
        fileType,
        fileName,
        AnalysisJobStatus.DONE,
        ok,
        reason,
        attempts,
        createdAt,
        Instant.now());
  }

  public AnalysisJob asFailed(String reason) {
    return new AnalysisJob(
        jobId,
        userId,
        fileType,
        fileName,
        AnalysisJobStatus.FAILED,
        false,
        reason,
        attempts,
        createdAt,
        Instant.now());
  }
}
