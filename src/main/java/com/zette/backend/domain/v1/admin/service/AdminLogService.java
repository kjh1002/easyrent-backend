package com.zette.backend.domain.v1.admin.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.zette.backend.domain.v1.admin.entity.AdminLog;
import com.zette.backend.domain.v1.admin.repository.AdminLogRepository;
import com.zette.backend.global.security.UserPrincipal;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자 감사 로그 서비스.
 *
 * <p>관리자의 중요 행동을 기록하고 조회합니다.
 */
@Service
@Slf4j
public class AdminLogService {

  private final AdminLogRepository adminLogRepository;
  private final ObjectMapper objectMapper = new ObjectMapper();

  public AdminLogService(AdminLogRepository adminLogRepository) {
    this.adminLogRepository = adminLogRepository;
  }

  /**
   * 현재 인증된 관리자 ID 조회.
   *
   * @return 관리자 사용자 ID, 인증되지 않은 경우 null
   */
  public Long getCurrentAdminId() {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (auth == null || !auth.isAuthenticated()) {
      return null;
    }
    Object principal = auth.getPrincipal();
    if (principal instanceof com.zette.backend.global.security.AdminPrincipal adminPrincipal) {
      return adminPrincipal.getId();
    }
    if (principal instanceof UserPrincipal userPrincipal) {
      return userPrincipal.getId();
    }
    return null;
  }

  /**
   * 관리자 행동 로그 기록.
   *
   * @param actionType 행동 유형
   * @param targetType 대상 유형 (USER, CONTRACT, REFUND 등)
   * @param targetId 대상 ID
   * @param description 설명
   * @param requestDetail 요청 상세 (JSON)
   */
  public void log(
      String actionType,
      String targetType,
      Long targetId,
      String description,
      Object requestDetail) {
    Long adminId = getCurrentAdminId();
    if (adminId == null) {
      log.warn("Admin log skipped: no authenticated admin. action={}", actionType);
      return;
    }

    String detailJson = null;
    if (requestDetail != null) {
      try {
        detailJson =
            requestDetail instanceof String
                ? (String) requestDetail
                : objectMapper.writeValueAsString(requestDetail);
      } catch (JsonProcessingException e) {
        log.warn("Failed to serialize request detail for admin log", e);
      }
    }

    adminLogRepository.save(
        AdminLog.builder()
            .adminUserId(adminId)
            .actionType(actionType)
            .targetType(targetType)
            .targetId(targetId)
            .description(description)
            .requestDetail(detailJson)
            .build());
  }

  /** 간단한 로그 기록 (대상 없음). */
  public void log(String actionType, String description) {
    log(actionType, null, null, description, null);
  }

  /** Map 형태의 요청 상세로 로그 기록. */
  public void log(
      String actionType,
      String targetType,
      Long targetId,
      String description,
      Map<String, Object> requestDetail) {
    log(actionType, targetType, targetId, description, (Object) requestDetail);
  }

  /** 관리자별 로그 조회. */
  public Page<AdminLog> findByAdminUserId(Long adminUserId, Pageable pageable) {
    return adminLogRepository.findByAdminUserIdOrderByCreatedAtDesc(adminUserId, pageable);
  }

  /** 행동 유형별 로그 조회. */
  public Page<AdminLog> findByActionType(String actionType, Pageable pageable) {
    return adminLogRepository.findByActionTypeOrderByCreatedAtDesc(actionType, pageable);
  }

  /** 전체 로그 조회 (최신순). */
  public Page<AdminLog> findAll(Pageable pageable) {
    Pageable sorted =
        PageRequest.of(
            pageable.getPageNumber(),
            pageable.getPageSize(),
            Sort.by(Sort.Direction.DESC, "createdAt"));
    return adminLogRepository.findAll(sorted);
  }

  /** 특정 로그 ID 목록 읽음 처리. */
  @Transactional
  public void markAsRead(List<Long> ids) {
    if (ids == null || ids.isEmpty()) return;
    adminLogRepository.markAsReadByIds(ids);
  }

  /** 전체 로그 읽음 처리. */
  @Transactional
  public void markAllAsRead() {
    adminLogRepository.markAllAsRead();
  }
}
