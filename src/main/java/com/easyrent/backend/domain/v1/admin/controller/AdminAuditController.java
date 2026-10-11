package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.domain.v1.admin.service.AdminLogService;
import com.easyrent.backend.global.security.AdminPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 민감정보(PII/금융) 열람 감사 API.
 *
 * <p>어드민 상세화면(거래 상세, 회원 상세 등)에서 블러 처리된 민감 섹션을 열람할 때 프론트가 호출한다. 어떤 관리자가 / 어떤 대상 데이터를 / 언제 열람했는지 기존
 * {@link com.easyrent.backend.domain.v1.admin.entity.AdminLog} 감사 로그에 통합 기록한다. (PIPA 대응)
 */
@RestController
@RequestMapping("/api/v1/admin/audit")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "관리자 - 감사 로그", description = "민감정보(PII/금융) 열람 감사 기록 API")
@SecurityRequirement(name = "JWT")
public class AdminAuditController {

  private final AdminLogService adminLogService;

  @PostMapping("/pii-access")
  @Operation(
      summary = "민감정보 열람 감사 기록",
      description = "관리자가 상세화면의 PII/금융 정보를 열람(블러 해제)할 때 감사 로그를 남긴다.")
  public ResponseEntity<Map<String, Object>> recordPiiAccess(
      @RequestBody PiiAccessRequest req,
      @AuthenticationPrincipal AdminPrincipal principal,
      HttpServletRequest httpRequest) {
    String adminName = principal != null ? principal.getUsername() : null;
    String ip = resolveClientIp(httpRequest);
    String userAgent = httpRequest.getHeader("User-Agent");

    boolean recorded =
        adminLogService.logPiiAccess(
            req.targetType(), req.targetId(), req.fields(), adminName, ip, userAgent);

    // 가용성 우선(PIPA 권고): 감사 기록이 실패하더라도 열람 자체는 막지 않고, 실패 사실만 응답으로 알린다.
    // 실패 원인은 서버 로그(logPiiAccess)에서 추적한다.
    return ResponseEntity.ok(Map.of("recorded", recorded));
  }

  /**
   * 원본 클라이언트 IP. 다른 PII 열람 API 도 재사용한다.
   *
   * <p>LB(nginx)가 넣는 X-Real-IP 를 우선한다 — nginx 는 Cloudflare 대역에서 온 요청만 CF-Connecting-IP 를 믿고, 직접
   * 접속(api 서브도메인)은 실제 접속 IP 를 쓴다. X-Forwarded-For 의 첫 값은 사용자가 보낸 헤더라 위조 가능하므로 쓰지 않고, 없을 때는 nginx 가
   * 덧붙인 마지막 값을 쓴다.
   */
  public static String resolveClientIp(HttpServletRequest req) {
    String realIp = req.getHeader("X-Real-IP");
    if (realIp != null && !realIp.isBlank()) {
      return realIp.trim();
    }
    String xff = req.getHeader("X-Forwarded-For");
    if (xff != null && !xff.isBlank()) {
      String[] hops = xff.split(",");
      return hops[hops.length - 1].trim();
    }
    return req.getRemoteAddr();
  }

  /**
   * PII 열람 감사 요청 바디.
   *
   * @param targetType 대상 유형 (PAYMENT_DETAIL | MEMBER_DETAIL | CONTRACT | LANDLORD_ACCOUNT |
   *     TENANT_INFO 등)
   * @param targetId 대상 식별자 (figma 코드/문자열 id — 예: "T0000000001", "M0001")
   * @param fields 열람한 민감 필드 목록 (선택)
   */
  public record PiiAccessRequest(String targetType, String targetId, List<String> fields) {}
}
