package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.domain.v1.admin.dto.AdminContractCancelRequest;
import com.easyrent.backend.domain.v1.admin.dto.AdminContractListItemResponse;
import com.easyrent.backend.domain.v1.admin.dto.AdminContractReviewApproveRequest;
import com.easyrent.backend.domain.v1.admin.dto.AdminContractReviewItemResponse;
import com.easyrent.backend.domain.v1.admin.dto.AdminContractReviewRejectRequest;
import com.easyrent.backend.domain.v1.admin.service.AdminContractService;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractFileVersionResponse;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractFileViewUrlResponse;
import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.contract.entity.Contract.PaymentType;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ReviewStage;
import com.easyrent.backend.global.security.AdminPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/contracts")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "관리자 - 계약", description = "관리자 계약 관리 API")
@SecurityRequirement(name = "JWT")
public class AdminContractController {

  private final AdminContractService adminContractService;

  @GetMapping
  @Operation(
      summary = "계약 목록",
      description = "전체 사용자의 계약 목록 조회 및 관리. status/reviewStage/paymentType/search 다중 필터.")
  public ResponseEntity<Page<AdminContractListItemResponse>> getContracts(
      @RequestParam(required = false) ContractStatus status,
      @RequestParam(required = false) ReviewStage reviewStage,
      @RequestParam(required = false) PaymentType paymentType,
      @RequestParam(required = false) String search,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    Page<Contract> entityPage =
        adminContractService.getContracts(status, reviewStage, paymentType, search, page, size);
    return ResponseEntity.ok(entityPage.map(AdminContractListItemResponse::from));
  }

  @GetMapping("/{id}/file-versions")
  @Operation(
      summary = "계약서 파일 버전 목록",
      description = "관리자가 특정 계약의 계약서 이미지 버전 이력 전체 조회. 업데이트 이력 포함. ADMIN 역할 필요.")
  public ResponseEntity<List<ContractFileVersionResponse>> getContractFileVersions(
      @PathVariable Long id) {
    List<ContractFileVersionResponse> response = adminContractService.getContractFileVersions(id);
    return ResponseEntity.ok(response);
  }

  @GetMapping("/{id}/file-url")
  @Operation(
      summary = "계약서 파일 조회 URL (현재 버전)",
      description = "관리자가 특정 계약의 현재 계약서 이미지 조회용 임시 URL 발급. 1시간 유효. ADMIN 역할 필요.")
  public ResponseEntity<ContractFileViewUrlResponse> getContractFileViewUrl(@PathVariable Long id) {
    ContractFileViewUrlResponse response = adminContractService.getContractFileViewUrl(id);
    return ResponseEntity.ok(response);
  }

  @DeleteMapping("/{id}")
  @Operation(summary = "계약 강제 해지", description = "관리자가 계약을 강제 해지 (사유 필수)")
  public ResponseEntity<Map<String, Object>> forceCancel(
      @PathVariable Long id, @RequestBody @Valid AdminContractCancelRequest request) {
    Map<String, Object> response = adminContractService.forceCancel(id, request);
    return ResponseEntity.ok(response);
  }

  @GetMapping("/pending-review")
  @Operation(
      summary = "수동 검수 대기 목록",
      description = "AI(Gemini)가 보류한 계약(reviewStage=AUTO_FAILED) 목록. 오래된 순.")
  public ResponseEntity<Page<AdminContractReviewItemResponse>> getPendingReview(
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    return ResponseEntity.ok(adminContractService.getPendingManualReview(page, size));
  }

  @PostMapping("/{id}/review/approve")
  @Operation(
      summary = "수동 검수 승인",
      description = "보류 상태 계약을 관리자가 직접 검수 후 승인. status=ACTIVE 로 전이, 사용자 알림 발송.")
  public ResponseEntity<AdminContractReviewItemResponse> approveReview(
      @PathVariable Long id, @RequestBody @Valid AdminContractReviewApproveRequest request) {
    return ResponseEntity.ok(adminContractService.approveReview(id, request));
  }

  @PostMapping("/{id}/review/reject")
  @Operation(
      summary = "수동 검수 반려",
      description = "보류 상태 계약을 관리자가 반려 (사유 필수). status=CANCELLED 로 전이, 사용자에게 사유 포함 알림 발송.")
  public ResponseEntity<AdminContractReviewItemResponse> rejectReview(
      @PathVariable Long id, @RequestBody @Valid AdminContractReviewRejectRequest request) {
    return ResponseEntity.ok(adminContractService.rejectReview(id, request));
  }

  @GetMapping("/{id}/landlord-account")
  @Operation(
      summary = "임대인 계좌번호 전체 열람 (+ PII 감사 로그)",
      description =
          "계약서 검수 상세에서 마스킹된 계좌번호를 원본과 대조할 때만 호출한다. 목록/부트스트랩 응답에는 마스킹 값만 포함되며 전체 값은 이 API 로만 나간다."
              + " 호출 시 누가/언제/어떤 계약의 계좌를 열람했는지 AdminLog(PII_ACCESS) 에 기록된다.")
  public ResponseEntity<Map<String, Object>> getLandlordAccount(
      @PathVariable Long id,
      @AuthenticationPrincipal AdminPrincipal principal,
      HttpServletRequest httpRequest) {
    String adminName = principal != null ? principal.getUsername() : null;
    String accountNumber =
        adminContractService.getLandlordAccountNumber(
            id,
            adminName,
            AdminAuditController.resolveClientIp(httpRequest),
            httpRequest.getHeader("User-Agent"));
    return ResponseEntity.ok(Map.of("accountNumber", accountNumber));
  }
}
