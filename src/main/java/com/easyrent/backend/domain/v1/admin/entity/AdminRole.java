package com.easyrent.backend.domain.v1.admin.entity;

/**
 * 관리자 역할 (RBAC). 모든 역할은 기존 어드민 API 호환을 위해 ROLE_ADMIN 권한도 함께 받는다.
 *
 * <ul>
 *   <li>{@link #SUPER_ADMIN} — 개발 담당 최고 관리자. 관리자 계정 관리 포함 모든 권한
 *   <li>{@link #OPERATOR} — SLP 운영 관리자. 회원/계약/거래 등 모든 운영 업무
 *   <li>{@link #VIEWER} — 단지 중간관리자. 회원·거래 조회만(마스킹 상태). 이체·계약서 검수·취소·개인정보 전체 열람은 불가 — 허용 목록은 {@code
 *       SecurityConfig.viewerAllowed}
 * </ul>
 */
public enum AdminRole {
  SUPER_ADMIN,
  OPERATOR,
  VIEWER
}
