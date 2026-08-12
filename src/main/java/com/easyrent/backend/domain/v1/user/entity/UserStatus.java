package com.easyrent.backend.domain.v1.user.entity;

/**
 * 사용자 계정 상태 — 도메인 단일 출처.
 *
 * <p>legacy {@link User#getDeleted()} boolean 과 함께 유지되며, 새 로직은 status 기반으로 작성.
 *
 * <ul>
 *   <li>{@link #ACTIVE} — 정상 사용 중
 *   <li>{@link #DORMANT} — 정보통신망법상 1년 미접속 휴면 (시스템 자동 전환, 재로그인 시 자동 해제)
 *   <li>{@link #SUSPENDED} — 관리자 직권 정지 (이상 계정 차단). 로그인 차단, 관리자만 해제 가능
 *   <li>{@link #WITHDRAWN} — 탈퇴. PII는 마스킹 보관, 원본은 WithdrawalLog에 보존
 * </ul>
 *
 * <p>DORMANT(휴면)와 SUSPENDED(정지)는 다르다: 휴면은 미접속으로 자동 발생하고 재로그인하면 풀리지만, 정지는 관리자가 의도적으로 막는 것이라 로그인으로
 * 풀리지 않고 관리자가 활성화해야 한다.
 */
public enum UserStatus {
  ACTIVE,
  DORMANT,
  SUSPENDED,
  WITHDRAWN
}
