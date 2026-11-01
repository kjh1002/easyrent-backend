package com.easyrent.backend.domain.v1.admin.service;

import com.easyrent.backend.domain.v1.admin.dto.AdminContractCancelRequest;
import com.easyrent.backend.domain.v1.admin.dto.AdminContractReviewApproveRequest;
import com.easyrent.backend.domain.v1.admin.dto.AdminContractReviewItemResponse;
import com.easyrent.backend.domain.v1.admin.dto.AdminContractReviewRejectRequest;
import com.easyrent.backend.domain.v1.admin.entity.AdminLog;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractFileVersionResponse;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractFileViewUrlResponse;
import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ReviewStage;
import com.easyrent.backend.domain.v1.contract.entity.ContractFileVersion;
import com.easyrent.backend.domain.v1.contract.repository.ContractFileVersionRepository;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.domain.v1.contract.service.ContractService;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.logging.SecurityAuditLogger;
import com.easyrent.backend.global.service.EncryptionService;
import com.easyrent.backend.global.util.MaskingUtil;
import com.easyrent.backend.global.util.OciUtil;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Slf4j
@RequiredArgsConstructor
public class AdminContractService {

  private final ContractRepository contractRepository;
  private final ContractFileVersionRepository contractFileVersionRepository;
  private final AdminLogService adminLogService;
  private final OciUtil ociUtil;
  private final ContractService contractService;
  private final EncryptionService encryptionService;
  private final SecurityAuditLogger securityAuditLogger;

  public Page<Contract> getContracts(
      ContractStatus status,
      ReviewStage reviewStage,
      Contract.PaymentType paymentType,
      String search,
      int page,
      int size) {
    String searchParam = (search != null && !search.isBlank()) ? search : null;
    Pageable pageable = PageRequest.of(page, size);
    return contractRepository.findAllForAdmin(
        status, reviewStage, paymentType, searchParam, pageable);
  }

  /**
   * 관리자용 계약서 파일 버전 목록 조회.
   *
   * <p>계약서 업데이트 이력 전체를 조회. 기존 계약(ContractFileVersion 없음)은 contractFileUrl을 v1으로 반환.
   *
   * @param contractId 계약 ID
   * @return 버전별 viewUrl 목록 (최신순)
   */
  public List<ContractFileVersionResponse> getContractFileVersions(Long contractId) {
    Contract contract =
        contractRepository
            .findByIdAndDeletedFalse(contractId)
            .orElseThrow(() -> new CustomException(ErrorCode.CONTRACT_NOT_FOUND));

    List<ContractFileVersion> versions =
        contractFileVersionRepository.findByContractIdOrderByVersionNumberDesc(contractId);
    List<ContractFileVersionResponse> result = new ArrayList<>();

    if (versions.isEmpty() && contract.getContractFileUrl() != null) {
      String viewUrl = ociUtil.createContractReadUrl(contract.getContractFileUrl());
      if (viewUrl != null) {
        result.add(
            ContractFileVersionResponse.builder()
                .versionNumber(1)
                .viewUrl(viewUrl)
                .expiresAt(new Date(System.currentTimeMillis() + 3600 * 1000L))
                .build());
      }
    } else {
      for (ContractFileVersion v : versions) {
        String viewUrl = ociUtil.createContractReadUrl(v.getFileUrl());
        if (viewUrl != null) {
          result.add(
              ContractFileVersionResponse.builder()
                  .versionNumber(v.getVersionNumber())
                  .viewUrl(viewUrl)
                  .expiresAt(new Date(System.currentTimeMillis() + 3600 * 1000L))
                  .build());
        }
      }
    }
    return result;
  }

  /**
   * 관리자용 계약서 파일 조회 URL 발급 (현재 버전).
   *
   * <p>ADMIN 역할로 인증된 상태에서 모든 계약서 파일을 조회할 수 있다.
   *
   * @param contractId 계약 ID
   * @return 조회용 임시 URL (1시간 유효)
   */
  public ContractFileViewUrlResponse getContractFileViewUrl(Long contractId) {
    Contract contract =
        contractRepository
            .findByIdAndDeletedFalse(contractId)
            .orElseThrow(() -> new CustomException(ErrorCode.CONTRACT_NOT_FOUND));
    String viewUrl = ociUtil.createContractReadUrl(contract.getContractFileUrl());
    if (viewUrl == null) {
      throw new CustomException(ErrorCode.INTERNAL_SERVER_ERROR);
    }
    Date expiresAt = new Date(System.currentTimeMillis() + 3600 * 1000L);
    return ContractFileViewUrlResponse.builder().viewUrl(viewUrl).expiresAt(expiresAt).build();
  }

  @Transactional
  public Map<String, Object> forceCancel(Long contractId, AdminContractCancelRequest request) {
    Contract contract =
        contractRepository
            .findByIdAndDeletedFalse(contractId)
            .orElseThrow(() -> new CustomException(ErrorCode.CONTRACT_NOT_FOUND));
    if (contract.getStatus() == ContractStatus.SCHEDULED
        || contract.getStatus() == ContractStatus.TRANSFERRING) {
      throw new CustomException(ErrorCode.CONTRACT_DELETE_PAYMENT_IN_PROGRESS);
    }

    LocalDateTime now = LocalDateTime.now();
    contract.setStatus(ContractStatus.CANCELLED);
    contract.setCancelledAt(now);
    contract.setDeleted(true);
    contractRepository.save(contract);

    adminLogService.log(
        com.easyrent.backend.domain.v1.admin.entity.AdminLog.ActionType.CONTRACT_FORCE_CANCEL,
        "CONTRACT",
        contractId,
        "계약 강제 해지: " + contract.getPropertyAddress(),
        Map.of("contractId", contractId, "reason", request.getReason()));

    securityAuditLogger.event(
        "contract_force_cancelled",
        null,
        "CONTRACT",
        contractId,
        SecurityAuditLogger.RESULT_SUCCESS);

    return Map.of(
        "message",
        "계약이 강제 해지되었습니다.",
        "contractId",
        contractId,
        "status",
        "CANCELLED",
        "reason",
        request.getReason(),
        "cancelledAt",
        now);
  }

  /** AI 자동 검수에서 보류된 계약 목록 (수동 검수 대기열). 오래된 순. */
  public Page<AdminContractReviewItemResponse> getPendingManualReview(int page, int size) {
    Pageable pageable = PageRequest.of(page, size);
    return contractRepository
        .findPendingManualReview(ReviewStage.AUTO_FAILED, pageable)
        .map(AdminContractReviewItemResponse::from);
  }

  /** 수동 검수 — 승인. ContractService에 위임 후 AdminLog 기록. */
  @Transactional
  public AdminContractReviewItemResponse approveReview(
      Long contractId, AdminContractReviewApproveRequest request) {
    Long adminId = currentAdminId();
    Contract contract =
        contractService.approveManualReview(contractId, adminId, request.getComment());

    // Map.of 는 null 값 허용 안 함 → HashMap 으로 (코멘트 미입력 케이스 처리)
    java.util.Map<String, Object> detail = new java.util.HashMap<>();
    detail.put("contractId", contractId);
    detail.put("comment", request.getComment());
    adminLogService.log(
        AdminLog.ActionType.CONTRACT_MANUAL_APPROVE,
        "CONTRACT",
        contractId,
        "계약 수동 검수 승인: " + contract.getPropertyAddress(),
        detail);

    // 주소·임차인 정보 등 PII 는 남기지 않고 식별자만. 코멘트/사유 원문도 남기지 않는다(AdminLog DB 에 보관).
    log.info(
        "[ADMIN_ACTION] contract_review_approved contractId={} adminId={} hasComment={}",
        contractId,
        adminId,
        request.getComment() != null && !request.getComment().isBlank());
    securityAuditLogger.event(
        "contract_review_approved",
        null,
        "CONTRACT",
        contractId,
        SecurityAuditLogger.RESULT_SUCCESS,
        Map.of("adminId", String.valueOf(adminId)));

    return AdminContractReviewItemResponse.from(contract);
  }

  /** 수동 검수 — 반려. 사유 필수. */
  @Transactional
  public AdminContractReviewItemResponse rejectReview(
      Long contractId, AdminContractReviewRejectRequest request) {
    Long adminId = currentAdminId();
    Contract contract =
        contractService.rejectManualReview(contractId, adminId, request.getReason());

    adminLogService.log(
        AdminLog.ActionType.CONTRACT_MANUAL_REJECT,
        "CONTRACT",
        contractId,
        "계약 수동 검수 반려: " + contract.getPropertyAddress(),
        Map.of("contractId", contractId, "reason", request.getReason()));

    log.info(
        "[ADMIN_ACTION] contract_review_rejected contractId={} adminId={} hasReason={}",
        contractId,
        adminId,
        request.getReason() != null && !request.getReason().isBlank());
    securityAuditLogger.event(
        "contract_review_rejected",
        null,
        "CONTRACT",
        contractId,
        SecurityAuditLogger.RESULT_SUCCESS,
        Map.of("adminId", String.valueOf(adminId)));

    return AdminContractReviewItemResponse.from(contract);
  }

  /**
   * 임대인 계좌번호 마스킹 값 조회. 목록/상세 응답용.
   *
   * <p>복호화 실패(키 불일치 등)나 미입력이면 null 을 반환해 화면에서 "-" 로 표시되게 한다. 평문은 반환하지 않으며 로그에도 남기지 않는다.
   */
  public String maskedLandlordAccount(Contract contract) {
    if (contract == null) {
      return null;
    }
    String plain = safeDecryptAccount(contract);
    return plain == null ? null : MaskingUtil.maskAccountNumber(plain);
  }

  /**
   * 임대인 계좌번호 전체 값 조회 (+ PII 열람 감사 로그).
   *
   * <p>계약서 원본과 대조가 필요할 때만 호출되는 열람 API 전용. 누가/언제/어떤 계약의 계좌를 봤는지 {@link AdminLog} 에 남긴 뒤 평문을 반환한다.
   * 평문은 응답으로만 나가며 서버 로그에는 절대 기록하지 않는다.
   *
   * @param contractId 계약 ID
   * @param adminName 열람 관리자 표시명 (AdminPrincipal.username)
   * @param ipAddress 요청 IP
   * @param userAgent 요청 User-Agent
   * @return 복호화된 계좌번호 평문
   */
  @Transactional
  public String getLandlordAccountNumber(
      Long contractId, String adminName, String ipAddress, String userAgent) {
    Contract contract =
        contractRepository
            .findById(contractId)
            .orElseThrow(() -> new CustomException(ErrorCode.CONTRACT_NOT_FOUND));

    String plain = safeDecryptAccount(contract);
    if (plain == null || plain.isBlank()) {
      // 미입력이거나 복호화 실패(키 로테이션 누락 등) — 스택트레이스 500 대신 의미 있는 404 로 알린다.
      throw new CustomException(ErrorCode.RESOURCE_NOT_FOUND);
    }

    adminLogService.logPiiAccess(
        AdminLog.PiiTargetType.LANDLORD_ACCOUNT,
        "C" + String.format("%08d", contractId),
        List.of("landlordAccountNumber"),
        adminName,
        ipAddress,
        userAgent);

    return plain;
  }

  /** 암호화된 계좌번호를 예외 안전하게 복호화. 미입력/복호화 실패 시 null. 평문·암호문은 로깅하지 않는다. */
  private String safeDecryptAccount(Contract contract) {
    String encrypted = contract.getLandlordAccountNumber();
    if (encrypted == null || encrypted.isBlank()) return null;
    try {
      String plain = encryptionService.decrypt(encrypted);
      return (plain == null || plain.isBlank()) ? null : plain;
    } catch (Exception e) {
      log.warn(
          "Landlord account decryption failed: contractId={}, cause={}",
          contract.getId(),
          e.getClass().getSimpleName());
      return null;
    }
  }

  private Long currentAdminId() {
    Long id = adminLogService.getCurrentAdminId();
    if (id == null) {
      throw new CustomException(ErrorCode.UNAUTHORIZED);
    }
    return id;
  }
}
