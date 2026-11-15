package com.easyrent.backend.domain.v1.user.entity;

/**
 * 사용자 계정 상태 — 도메인 단일 출처.
 *
 * <p>legacy {@link User#getDeleted()} boolean 과 함께 유지되며, 새 로직은 status 기반으로 작성.
 *
 * <ul>
 *   <li>{@link #ACTIVE} — 정상 사용 중
 *   <li>{@link #SUSPENDED} — 관리자 직권 정지 (이상 계정 차단). 로그인 차단, 관리자만 해제 가능
 *   <li>{@link #WITHDRAWN} — 탈퇴. PII는 마스킹 보관, 원본은 WithdrawalLog에 보존
 * </ul>
 *
 * <p>휴면(DORMANT)은 폐지 — 휴면 전환 의무가 없어져 미접속 회원도 탈퇴 전까지 ACTIVE 로 유지하고, 파기는 처리방침에 고지한 보관 기간(탈퇴 후
 * 30일·1년·5년)에 따라서만 한다.
 */
public enum UserStatus {
  ACTIVE,
  SUSPENDED,
  WITHDRAWN
}
