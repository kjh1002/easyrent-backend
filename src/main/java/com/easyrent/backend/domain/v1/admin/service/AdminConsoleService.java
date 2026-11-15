package com.easyrent.backend.domain.v1.admin.service;

import com.easyrent.backend.domain.v1.admin.dto.AdminConsoleContractResponse;
import com.easyrent.backend.domain.v1.admin.dto.AdminConsoleMemberResponse;
import com.easyrent.backend.domain.v1.admin.dto.AdminContractReviewApproveRequest;
import com.easyrent.backend.domain.v1.admin.dto.AdminContractReviewRejectRequest;
import com.easyrent.backend.domain.v1.admin.dto.AdminForceWithdrawRequest;
import com.easyrent.backend.domain.v1.admin.entity.AdminLog;
import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.domain.v1.payment.service.PaymentService;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.entity.UserStatus;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.util.OciUtil;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 어드민 SPA(figma.site) 쓰기 액션 어댑터.
 *
 * <p>figma 디자인이 쓰는 식별자(memberCode "M...", contract "C0000...", transaction "T0000...") 와 3-state
 * 상태값을 도메인 연산으로 변환하고, 실제 처리는 기존 도메인/어드민 서비스에 위임한다. 신규 비즈니스 로직을 만들지 않고 figma ↔ 도메인 사이의 번역만 담당.
 */
@Service
@RequiredArgsConstructor
public class AdminConsoleService {

  /** 계약서 미리보기 서명 URL 만료(초). PII 보호 위해 단기로만 노출. */
  private static final long CONTRACT_FILE_URL_EXPIRY_SECONDS = 300; // 5분

  private final UserRepository userRepository;
  private final AdminUserService adminUserService;
  private final AdminContractService adminContractService;
  private final PaymentService paymentService;
  private final ContractRepository contractRepository;
  private final AdminLogService adminLogService;
  private final OciUtil ociUtil;

  @Transactional
  public AdminConsoleMemberResponse revealMember(
      String memberCode, String adminName, String ipAddress, String userAgent) {
    User user =
        userRepository
            .findByMemberCode(memberCode)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));
    adminLogService.logPiiAccess(
        AdminLog.PiiTargetType.MEMBER_DETAIL,
        memberCode,
        List.of("email", "phone", "birthDate"),
        adminName,
        ipAddress,
        userAgent);
    return AdminConsoleMemberResponse.withPii(user);
  }

  @Transactional
  public List<AdminConsoleMemberResponse> exportMembers(
      String adminName, String ipAddress, String userAgent) {
    List<AdminConsoleMemberResponse> rows =
        userRepository.findAll().stream()
            .filter(u -> Boolean.TRUE.equals(u.getSignupCompleted()))
            .map(AdminConsoleMemberResponse::withPii)
            .toList();
    adminLogService.logPiiAccess(
        AdminLog.PiiTargetType.MEMBER_EXPORT,
        "rows=" + rows.size(),
        List.of("name", "email", "phone", "status", "joinDate"),
        adminName,
        ipAddress,
        userAgent);
    return rows;
  }

  /**
   * 어드민 SPA 부트스트랩용 계약 목록.
   *
   * <p>계좌번호는 여기서 복호화 → 마스킹까지만 하고 전체 값은 절대 담지 않는다. (전체 값은 {@code GET
   * /api/v1/admin/contracts/{id}/landlord-account} 열람 API 로만 나가며 감사 로그가 남는다.)
   */
  @Transactional(readOnly = true)
  public List<AdminConsoleContractResponse> listContracts() {
    return contractRepository.findAll().stream()
        .filter(c -> !Boolean.TRUE.equals(c.getDeleted()))
        .filter(c -> !c.getUser().isRetentionOnly()) // 분리 보관 대상은 일반 조회에서 제외
        .map(
            c ->
                AdminConsoleContractResponse.from(c, adminContractService.maskedLandlordAccount(c)))
        .collect(Collectors.toList());
  }

  /** 회원 상태 변경: active → ACTIVE, suspended → SUSPENDED(관리자 직권 정지), withdrawn → 강제 탈퇴. */
  @Transactional
  public void updateMemberStatus(String memberCode, String status) {
    User user =
        userRepository
            .findByMemberCode(memberCode)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    switch (status == null ? "" : status) {
      case "active":
        // 탈퇴(deleted=true) 상태면 status 변경만으로는 로그인 차단이 안 풀린다.
        // 삭제 플래그 해제 + PII 원복(WithdrawalLog 기반)까지 기존 복구 흐름 재사용.
        if (Boolean.TRUE.equals(user.getDeleted())) {
          adminUserService.restoreUser(user.getId());
        }
        user.setStatus(UserStatus.ACTIVE);
        userRepository.save(user);
        logStatusChange(user, "활성(정지 해제)");
        break;
      case "suspended":
        // 관리자 직권 정지 — 휴면(DORMANT, 미접속 자동)과 구분되는 의도적 차단. 로그인 차단됨.
        user.setStatus(UserStatus.SUSPENDED);
        userRepository.save(user);
        logStatusChange(user, "정지");
        break;
      case "withdrawn":
        // 활성 계약 검증/PII 마스킹/탈퇴 이력까지 기존 강제 탈퇴 흐름 재사용.
        adminUserService.forceWithdraw(
            user.getId(), AdminForceWithdrawRequest.builder().reason("관리자 직권 탈퇴").build());
        break;
      default:
        throw new CustomException(ErrorCode.INVALID_INPUT);
    }
  }

  private void logStatusChange(User user, String to) {
    adminLogService.log(
        AdminLog.ActionType.USER_STATUS_CHANGE,
        "USER",
        user.getId(),
        "회원 상태 변경: " + to,
        Map.of("memberCode", String.valueOf(user.getMemberCode()), "status", to));
  }

  /** 계약 수동 검수 승인. figma contract id("C0000...") → 도메인 contractId 로 변환 후 위임. */
  @Transactional
  public void approveContract(String figmaContractId, String comment) {
    Long contractId = parseFigmaId(figmaContractId);
    adminContractService.approveReview(
        contractId, AdminContractReviewApproveRequest.builder().comment(comment).build());
  }

  /** 계약 수동 검수 반려. 사유 필수. */
  @Transactional
  public void rejectContract(String figmaContractId, String reason) {
    Long contractId = parseFigmaId(figmaContractId);
    adminContractService.rejectReview(
        contractId, AdminContractReviewRejectRequest.builder().reason(reason).build());
  }

  /** 결제 강제 취소. figma transaction id("T0000...") → 도메인 paymentId 로 변환 후 위임. */
  @Transactional
  public void cancelTransaction(
      String figmaTransactionId, String reason, boolean pgAlreadyCanceled) {
    Long paymentId = parseFigmaId(figmaTransactionId);
    paymentService.adminForceCancel(paymentId, reason, true, pgAlreadyCanceled);
  }

  /**
   * 계약서 파일 미리보기용 단기 서명 URL 발급 + 열람 감사 로그.
   *
   * <p>다운로드 기능은 폐지(PII 보호). 영구 URL 노출 대신 OCI 읽기 PAR(만료형)을 발급하고, 누가 어떤 계약서를 열람했는지 AdminLog 에 남긴다.
   *
   * @return {url, available, expiresInSeconds} — 파일 미연결/발급 실패 시 available=false
   */
  @Transactional
  public Map<String, Object> getContractFileUrl(String figmaContractId, String type) {
    Long contractId = parseFigmaId(figmaContractId);
    Contract contract =
        contractRepository
            .findById(contractId)
            .orElseThrow(() -> new CustomException(ErrorCode.RESOURCE_NOT_FOUND));

    // 미리보기 URL 은 단기(5분) 만료 — PII 보호. 영구/장기 URL 노출 금지.
    String fileUrl =
        switch (type) {
          case "lease" -> contract.getContractFileUrl();
          case "business" -> contract.getBusinessFileUrl();
          case "extension" -> contract.getExtensionFileUrl();
          default -> throw new CustomException(ErrorCode.INVALID_INPUT);
        };
    String url = ociUtil.createContractReadUrl(fileUrl, CONTRACT_FILE_URL_EXPIRY_SECONDS);

    // 열람 감사 로그 — 누가/언제/어떤 계약서를 열람했는지 추적.
    adminLogService.log(
        AdminLog.ActionType.CONTRACT_FILE_VIEW,
        "CONTRACT",
        contractId,
        "계약서 파일 열람: " + contract.getPropertyAddress(),
        Map.of("contractId", contractId, "fileType", type));

    Map<String, Object> result = new HashMap<>();
    result.put("url", url);
    result.put("available", url != null);
    result.put("expiresInSeconds", CONTRACT_FILE_URL_EXPIRY_SECONDS);
    return result;
  }

  /** "C00000001" / "T0000000001" 처럼 접두 문자 + 0패딩된 figma id 에서 숫자 도메인 id 추출. */
  private Long parseFigmaId(String figmaId) {
    if (figmaId == null) {
      throw new CustomException(ErrorCode.INVALID_INPUT);
    }
    String digits = figmaId.replaceAll("[^0-9]", "");
    if (digits.isEmpty()) {
      throw new CustomException(ErrorCode.INVALID_INPUT);
    }
    try {
      return Long.parseLong(digits);
    } catch (NumberFormatException e) {
      throw new CustomException(ErrorCode.INVALID_INPUT);
    }
  }
}
