package com.zette.backend.domain.v1.admin.service;

import com.zette.backend.domain.v1.admin.dto.AdminContractCancelRequest;
import com.zette.backend.domain.v1.admin.dto.AdminContractReviewApproveRequest;
import com.zette.backend.domain.v1.admin.dto.AdminContractReviewItemResponse;
import com.zette.backend.domain.v1.admin.dto.AdminContractReviewRejectRequest;
import com.zette.backend.domain.v1.admin.entity.AdminLog;
import com.zette.backend.domain.v1.contract.dto.response.ContractFileVersionResponse;
import com.zette.backend.domain.v1.contract.dto.response.ContractFileViewUrlResponse;
import com.zette.backend.domain.v1.contract.entity.Contract;
import com.zette.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.zette.backend.domain.v1.contract.entity.Contract.ReviewStage;
import com.zette.backend.domain.v1.contract.entity.ContractFileVersion;
import com.zette.backend.domain.v1.contract.repository.ContractFileVersionRepository;
import com.zette.backend.domain.v1.contract.repository.ContractRepository;
import com.zette.backend.domain.v1.contract.service.ContractService;
import com.zette.backend.global.exception.CustomException;
import com.zette.backend.global.exception.ErrorCode;
import com.zette.backend.global.util.OciUtil;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminContractService {

  private final ContractRepository contractRepository;
  private final ContractFileVersionRepository contractFileVersionRepository;
  private final AdminLogService adminLogService;
  private final OciUtil ociUtil;
  private final ContractService contractService;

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

    LocalDateTime now = LocalDateTime.now();
    contract.setStatus(ContractStatus.CANCELLED);
    contract.setCancelledAt(now);
    contract.setDeleted(true);
    contractRepository.save(contract);

    adminLogService.log(
        com.zette.backend.domain.v1.admin.entity.AdminLog.ActionType.CONTRACT_FORCE_CANCEL,
        "CONTRACT",
        contractId,
        "계약 강제 해지: " + contract.getPropertyAddress(),
        Map.of("contractId", contractId, "reason", request.getReason()));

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

    return AdminContractReviewItemResponse.from(contract);
  }

  private Long currentAdminId() {
    Long id = adminLogService.getCurrentAdminId();
    if (id == null) {
      throw new CustomException(ErrorCode.UNAUTHORIZED);
    }
    return id;
  }
}
