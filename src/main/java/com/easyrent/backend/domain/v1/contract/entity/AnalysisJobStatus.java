package com.easyrent.backend.domain.v1.contract.entity;

/** 비동기 문서 분석 잡 상태 머신. */
public enum AnalysisJobStatus {
  PENDING,
  PROCESSING,
  DONE,
  FAILED,
  CANCELLED
}
