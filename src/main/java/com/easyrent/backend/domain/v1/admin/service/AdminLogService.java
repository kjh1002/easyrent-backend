package com.easyrent.backend.domain.v1.admin.service;

import com.easyrent.backend.domain.v1.admin.entity.AdminLog;
import com.easyrent.backend.domain.v1.admin.repository.AdminLogRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.logging.RequestLoggingFilter;
import com.easyrent.backend.global.logging.SecurityAuditLogger;
import com.easyrent.backend.global.security.UserPrincipal;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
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
  private final SecurityAuditLogger securityAuditLogger;
  private final ObjectMapper objectMapper = new ObjectMapper();

  public AdminLogService(
      AdminLogRepository adminLogRepository, SecurityAuditLogger securityAuditLogger) {
    this.adminLogRepository = adminLogRepository;
    this.securityAuditLogger = securityAuditLogger;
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
    if (principal instanceof com.easyrent.backend.global.security.AdminPrincipal adminPrincipal) {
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
    logAs(getCurrentAdminId(), actionType, targetType, targetId, description, requestDetail);
  }

  /** 행위자를 직접 지정하는 기록 — 로그인처럼 아직 인증 컨텍스트가 없는 시점에 쓴다. */
  public void logAs(
      Long adminId,
      String actionType,
      String targetType,
      Long targetId,
      String description,
      Object requestDetail) {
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
            .ipAddress(MDC.get(RequestLoggingFilter.MDC_CLIENT_IP))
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

  /**
   * 민감정보(PII/금융) 열람 감사 기록.
   *
   * <p>어드민 상세화면에서 블러 처리된 민감 섹션을 열람할 때 호출한다. 관리자 id/이름, 대상 유형/식별자, 열람 필드, 요청 IP/UserAgent 를 함께 남겨
   * PIPA 대응 및 사후 추적이 가능하도록 한다.
   *
   * <p>기록 우선: 열람자를 알 수 없거나 기록 저장에 실패하면 {@link ErrorCode#AUDIT_LOG_FAILED} 를 던져 호출부가 민감정보를 응답하지 못하게
   * 한다 — 기록 없는 열람은 허용하지 않는다.
   *
   * @param targetType 대상 유형 (PAYMENT_DETAIL | MEMBER_DETAIL | CONTRACT | LANDLORD_ACCOUNT |
   *     TENANT_INFO 등)
   * @param targetKey 대상 식별자 (figma 코드/문자열 id — 예: "T0000000001", "M0001")
   * @param fields 열람한 민감 필드 목록 (선택)
   * @param adminName 열람 관리자 표시명 (AdminPrincipal.username)
   * @param ipAddress 요청 IP (선택)
   * @param userAgent 요청 User-Agent (선택)
   */
  public void logPiiAccess(
      String targetType,
      String targetKey,
      List<String> fields,
      String adminName,
      String ipAddress,
      String userAgent) {
    if (getCurrentAdminId() == null) {
      log.warn("PII access denied: no authenticated admin. targetType={}", targetType);
      throw new CustomException(ErrorCode.AUDIT_LOG_FAILED);
    }
    try {
      Map<String, Object> detail = new LinkedHashMap<>();
      if (targetKey != null) detail.put("targetKey", targetKey);
      if (fields != null && !fields.isEmpty()) detail.put("fields", fields);
      if (adminName != null) detail.put("adminName", adminName);
      if (ipAddress != null) detail.put("ip", ipAddress);
      if (userAgent != null) detail.put("userAgent", userAgent);

      String description = "민감정보 열람: " + targetType + (targetKey != null ? " #" + targetKey : "");

      log(
          AdminLog.ActionType.PII_ACCESS,
          targetType,
          extractNumericId(targetKey),
          description,
          detail);

      // DB 감사 테이블과 별개로 파일(security.jsonl)에도 남긴다 — DB 가 지워져도 증거가 남도록.
      // 열람한 '값'이 아니라 대상 식별자와 필드명만 기록한다.
      Map<String, String> extra = new LinkedHashMap<>();
      extra.put("targetKey", targetKey == null ? "-" : targetKey);
      extra.put("fields", (fields == null || fields.isEmpty()) ? "-" : String.join(",", fields));
      securityAuditLogger.event(
          "admin_pii_access",
          adminName,
          targetType,
          extractNumericId(targetKey),
          SecurityAuditLogger.RESULT_SUCCESS,
          extra);
    } catch (Exception e) {
      log.warn(
          "PII access audit log failed: targetType={}, targetKey={}", targetType, targetKey, e);
      throw new CustomException(ErrorCode.AUDIT_LOG_FAILED);
    }
  }

  /** figma 코드/문자열 id("T0000000001", "M0001")에서 뒤쪽 숫자만 뽑아 Long 으로. 없거나 오버플로면 null. */
  private static Long extractNumericId(String key) {
    if (key == null) return null;
    String digits = key.replaceAll("\\D", "");
    if (digits.isEmpty()) return null;
    try {
      return Long.parseLong(digits);
    } catch (NumberFormatException e) {
      return null;
    }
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
