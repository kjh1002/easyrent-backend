package com.easyrent.backend.domain.v1.admin.entity;

/**
 * 관리자 역할 (RBAC). 모든 역할은 기존 어드민 API 호환을 위해 ROLE_ADMIN 권한도 함께 받는다.
 *
 * <ul>
 *   <li>{@link #SUPER_ADMIN} — 최고 관리자. 관리자 계정 관리 포함 모든 권한
 *   <li>{@link #OPERATOR} — 운영자. 회원/계약/거래 등 일상 운영
 *   <li>{@link #VIEWER} — 읽기 전용
 * </ul>
 */
public enum AdminRole {
  SUPER_ADMIN,
  OPERATOR,
  VIEWER
}
