package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.domain.v1.admin.dto.AdminConsoleCancelRequest;
import com.easyrent.backend.domain.v1.admin.dto.AdminConsoleContractResponse;
import com.easyrent.backend.domain.v1.admin.dto.AdminConsoleMemberResponse;
import com.easyrent.backend.domain.v1.admin.dto.AdminConsoleMemberStatusRequest;
import com.easyrent.backend.domain.v1.admin.dto.AdminConsoleNotificationResponse;
import com.easyrent.backend.domain.v1.admin.dto.AdminConsoleTransactionResponse;
import com.easyrent.backend.domain.v1.admin.dto.AdminContractReviewApproveRequest;
import com.easyrent.backend.domain.v1.admin.dto.AdminContractReviewRejectRequest;
import com.easyrent.backend.domain.v1.admin.entity.AdminAccount;
import com.easyrent.backend.domain.v1.admin.entity.AdminLog;
import com.easyrent.backend.domain.v1.admin.entity.Complex;
import com.easyrent.backend.domain.v1.admin.repository.AdminAccountRepository;
import com.easyrent.backend.domain.v1.admin.repository.ComplexRepository;
import com.easyrent.backend.domain.v1.admin.service.AdminConsoleService;
import com.easyrent.backend.domain.v1.admin.service.AdminContractService;
import com.easyrent.backend.domain.v1.admin.service.AdminLogService;
import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.payment.entity.TransferRequest;
import com.easyrent.backend.domain.v1.payment.repository.PaymentRepository;
import com.easyrent.backend.domain.v1.payment.repository.TransferRequestRepository;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.global.security.AdminPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 어드민 SPA(figma.site 디자인)가 기대하는 데이터 모양 그대로 노출하는 엔드포인트.
 *
 * <p>한 번에 members/transactions/contracts 세 배열을 모두 반환 — figma.site 가 mockData.ts 처럼 정적 배열로 가지고 있는
 * 구조와 1:1 호환. SPA 에서 top-level await 로 한 번 호출.
 */
@RestController
@RequestMapping("/api/v1/admin/console")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "관리자 - figma 디자인 호환", description = "figma.site 디자인이 기대하는 모양으로 어드민 데이터 노출")
@SecurityRequirement(name = "JWT")
public class AdminConsoleController {

  private final UserRepository userRepository;
  private final ContractRepository contractRepository;
  private final PaymentRepository paymentRepository;
  private final TransferRequestRepository transferRequestRepository;
  private final AdminConsoleService adminFigmaService;
  private final AdminAccountRepository adminAccountRepository;
  private final ComplexRepository complexRepository;

  /** 다날 일반정산 가맹점 ID(CPID) — '취소 요청' 건의 다날 메일 양식에만 내려준다(선정산은 취소 불가). */
  @org.springframework.beans.factory.annotation.Value("${danal.merchant-id}")
  private String danalMerchantId;

  private final AdminContractService adminContractService;
  private final AdminLogService adminLogService;
  private static final Duration BOOTSTRAP_LOG_INTERVAL = Duration.ofMinutes(10);
  private final Map<Long, Instant> lastBootstrapLog = new ConcurrentHashMap<>();

  @GetMapping("/bootstrap")
  @Operation(summary = "어드민 SPA 부트스트랩 — members/transactions/contracts 한꺼번에")
  public Map<String, Object> bootstrap(@AuthenticationPrincipal AdminPrincipal principal) {
    boolean viewer = isViewer(principal);
    Long complexId = viewer ? viewerComplexId(principal) : null;
    List<Contract> scoped = viewer ? complexContracts(complexId) : List.of();
    Set<Long> contractIds = scoped.stream().map(Contract::getId).collect(Collectors.toSet());
    Set<Long> userIds = scoped.stream().map(c -> c.getUser().getId()).collect(Collectors.toSet());

    List<AdminConsoleMemberResponse> members =
        userRepository.findAll().stream()
            .filter(u -> !viewer || userIds.contains(u.getId()))
            .filter(u -> !u.isRetentionOnly()) // 분리 보관 대상은 일반 조회에서 제외
            // 가입 완료된 회원만 노출 (OAuth 만 하고 가입 미완료인 pending 유저는 name/phone 이 null → 제외)
            .filter(u -> Boolean.TRUE.equals(u.getSignupCompleted()))
            .map(AdminConsoleMemberResponse::from)
            .collect(Collectors.toList());

    // 계좌번호 복호화/마스킹이 필요해 서비스에 위임 (전체 계좌번호는 응답에 포함되지 않음).
    List<AdminConsoleContractResponse> contracts =
        adminFigmaService.listContracts().stream()
            .filter(c -> !viewer || (complexId != null && complexId.equals(c.getComplexId())))
            .collect(Collectors.toList());

    Map<Long, TransferRequest> latestTransfers =
        transferRequestRepository.findAll().stream()
            .collect(
                Collectors.toMap(
                    r -> r.getPayment().getId(), r -> r, (a, b) -> a.getId() > b.getId() ? a : b));

    List<AdminConsoleTransactionResponse> transactions =
        paymentRepository.findAll().stream()
            .filter(p -> !viewer || inContracts(p, contractIds))
            .filter(p -> p.getUser() == null || !p.getUser().isRetentionOnly())
            .map(
                p ->
                    AdminConsoleTransactionResponse.from(
                        p,
                        adminContractService.maskedLandlordAccount(p.getContract()),
                        latestTransfers.get(p.getId()),
                        danalMerchantId))
            .collect(Collectors.toList());

    Instant now = Instant.now();
    Long adminId = principal == null ? 0L : principal.getId();
    Instant last = lastBootstrapLog.get(adminId);
    if (last == null || last.plus(BOOTSTRAP_LOG_INTERVAL).isBefore(now)) {
      lastBootstrapLog.put(adminId, now);
      adminLogService.log(
          AdminLog.ActionType.CONSOLE_DATA_VIEW,
          "콘솔 데이터 조회: 회원 "
              + members.size()
              + "명, 거래 "
              + transactions.size()
              + "건, 계약 "
              + contracts.size()
              + "건");
    }

    return Map.of(
        "role", principal == null ? "" : principal.getRole(), // 화면 메뉴·버튼 표시용(권한 판정은 서버)
        "members", members,
        "transactions", transactions,
        "contracts", contracts,
        "complexes",
            complexRepository.findAll().stream()
                .filter(c -> !viewer || c.getId().equals(complexId))
                .map(AdminConsoleController::complexSummary)
                .collect(Collectors.toList()));
  }

  static Map<String, Object> complexSummary(Complex c) {
    Map<String, Object> m = new java.util.HashMap<>();
    m.put("id", c.getId());
    m.put("name", c.getName());
    m.put("address", c.getAddress());
    return m;
  }

  private Long viewerComplexId(AdminPrincipal principal) {
    return principal == null
        ? null
        : adminAccountRepository
            .findById(principal.getId())
            .map(AdminAccount::getComplexId)
            .orElse(null);
  }

  private List<Contract> complexContracts(Long complexId) {
    if (complexId == null) {
      return List.of();
    }
    return contractRepository.findAll().stream()
        .filter(c -> !Boolean.TRUE.equals(c.getDeleted()))
        .filter(c -> Objects.equals(complexId, c.getComplexId()))
        .collect(Collectors.toList());
  }

  private static boolean inContracts(Payment p, Set<Long> contractIds) {
    return p.getContract() != null && contractIds.contains(p.getContract().getId());
  }

  @GetMapping("/notifications")
  @Operation(
      summary = "어드민 SPA 알림 피드 — 최근 계약 검수대기 / 결제 실패 / 신규 가입",
      description =
          "figma Header 의 Notification[] 형태로 반환. 별도 알림 저장소 없이 도메인 이벤트에서 파생하며 최신순 정렬, 최대 30건.")
  public List<AdminConsoleNotificationResponse> notifications(
      @AuthenticationPrincipal AdminPrincipal principal) {
    LocalDateTime now = LocalDateTime.now();
    boolean viewer = isViewer(principal);
    List<Contract> scoped = viewer ? complexContracts(viewerComplexId(principal)) : List.of();
    Set<Long> contractIds = scoped.stream().map(Contract::getId).collect(Collectors.toSet());
    Set<Long> userIds = scoped.stream().map(c -> c.getUser().getId()).collect(Collectors.toSet());

    Stream<AdminConsoleNotificationResponse> contracts =
        viewer
            ? Stream.empty()
            : contractRepository.findAll().stream()
                .filter(c -> c.getStatus() == Contract.ContractStatus.REVIEW_PENDING)
                .map(c -> AdminConsoleNotificationResponse.contract(c, now));

    Stream<AdminConsoleNotificationResponse> payments =
        paymentRepository.findAll().stream()
            .filter(p -> p.getStatus() == Payment.PaymentStatus.FAILED)
            .filter(p -> !viewer || inContracts(p, contractIds))
            .map(p -> AdminConsoleNotificationResponse.payment(p, now));

    Stream<AdminConsoleNotificationResponse> members =
        userRepository.findAll().stream()
            .filter(u -> !Boolean.TRUE.equals(u.getDeleted()))
            .filter(u -> !viewer || userIds.contains(u.getId()))
            .map(u -> AdminConsoleNotificationResponse.member(u, now));

    List<AdminConsoleNotificationResponse> feed =
        Stream.of(contracts, payments, members)
            .flatMap(s -> s)
            .sorted(
                Comparator.comparing(
                    AdminConsoleNotificationResponse::getOccurredAt,
                    Comparator.nullsLast(Comparator.reverseOrder())))
            .limit(30)
            .collect(Collectors.toList());
    adminLogService.log(AdminLog.ActionType.CONSOLE_DATA_VIEW, "콘솔 알림 조회: " + feed.size() + "건");
    return feed;
  }

  /** 최고·운영 관리자가 아니면 전부 조회 전용(단지 중간관리자)으로 본다 — SecurityConfig.adminAccess 와 같은 기준. */
  private static boolean isViewer(AdminPrincipal principal) {
    String role = principal == null ? null : principal.getRole();
    return !"SUPER_ADMIN".equals(role) && !"OPERATOR".equals(role);
  }

  @PatchMapping("/members/{memberCode}/status")
  @Operation(summary = "회원 상태 변경 — active | suspended | withdrawn")
  public Map<String, Object> updateMemberStatus(
      @PathVariable String memberCode,
      @RequestBody @Valid AdminConsoleMemberStatusRequest request) {
    adminFigmaService.updateMemberStatus(memberCode, request.getStatus());
    return Map.of("memberCode", memberCode, "status", request.getStatus());
  }

  @GetMapping("/members/{code}/pii")
  @Operation(summary = "회원 개인정보 전체 열람 (+ PII 감사 로그)")
  public AdminConsoleMemberResponse revealMember(
      @PathVariable String code,
      @AuthenticationPrincipal AdminPrincipal principal,
      HttpServletRequest request) {
    return adminFigmaService.revealMember(
        code,
        principal != null ? principal.getUsername() : null,
        AdminAuditController.resolveClientIp(request),
        request.getHeader("User-Agent"));
  }

  @GetMapping("/export/members")
  @Operation(summary = "회원 엑셀 내보내기용 전체 데이터 (+ 내보내기 감사 로그)")
  public Map<String, Object> exportMembers(
      @AuthenticationPrincipal AdminPrincipal principal, HttpServletRequest request) {
    return Map.of(
        "members",
        adminFigmaService.exportMembers(
            principal != null ? principal.getUsername() : null,
            AdminAuditController.resolveClientIp(request),
            request.getHeader("User-Agent")));
  }

  @GetMapping("/contracts/{id}/file-url")
  @Operation(
      summary = "계약서 파일 미리보기용 단기 서명 URL 발급 (+ 열람 감사 로그)",
      description = "다운로드는 폐지. 만료형 OCI 읽기 PAR 을 발급하고 누가 열람했는지 AdminLog 에 기록한다.")
  public Map<String, Object> contractFileUrl(
      @PathVariable String id, @RequestParam(defaultValue = "lease") String type) {
    return adminFigmaService.getContractFileUrl(id, type);
  }

  @PostMapping("/contracts/{id}/approve")
  @Operation(summary = "계약 수동 검수 승인")
  public Map<String, Object> approveContract(
      @PathVariable String id,
      @RequestBody(required = false) AdminContractReviewApproveRequest request) {
    String comment = request != null ? request.getComment() : null;
    adminFigmaService.approveContract(id, comment);
    return Map.of("id", id, "status", "approved");
  }

  @PostMapping("/contracts/{id}/reject")
  @Operation(summary = "계약 수동 검수 반려 — 사유 필수")
  public Map<String, Object> rejectContract(
      @PathVariable String id, @RequestBody @Valid AdminContractReviewRejectRequest request) {
    adminFigmaService.rejectContract(id, request.getReason());
    return Map.of("id", id, "status", "rejected", "rejectReason", request.getReason());
  }

  @PostMapping("/transactions/{id}/cancel")
  @Operation(summary = "결제 강제 취소 — 임대인 송금 전(transferredAt==null)만 가능")
  public Map<String, Object> cancelTransaction(
      @PathVariable String id, @RequestBody(required = false) AdminConsoleCancelRequest request) {
    String reason = request != null ? request.getReason() : null;
    boolean pgAlreadyCanceled =
        request != null && Boolean.TRUE.equals(request.getPgAlreadyCanceled());
    adminFigmaService.cancelTransaction(id, reason, pgAlreadyCanceled);
    return Map.of("id", id, "status", "canceled");
  }
}
