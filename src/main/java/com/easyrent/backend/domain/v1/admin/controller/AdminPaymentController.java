package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.domain.v1.admin.dto.AdminReceiptAttachRequest;
import com.easyrent.backend.domain.v1.admin.dto.AdminTransferCompleteRequest;
import com.easyrent.backend.domain.v1.admin.dto.AdminTransferFailRequest;
import com.easyrent.backend.domain.v1.admin.dto.AdminTransferRegisterRequest;
import com.easyrent.backend.domain.v1.admin.dto.AdminTransferSheetRequest;
import com.easyrent.backend.domain.v1.admin.service.AdminPaymentService;
import com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentMethod;
import com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentStatus;
import com.easyrent.backend.global.security.AdminPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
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

@RestController
@RequestMapping("/api/v1/admin/payments")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "관리자 - 결제", description = "관리자 결제 관리 API")
@SecurityRequirement(name = "JWT")
public class AdminPaymentController {

  private final AdminPaymentService adminPaymentService;

  @GetMapping
  @Operation(summary = "결제 목록", description = "전체 사용자의 결제 내역 조회 및 관리")
  public ResponseEntity<Map<String, Object>> getPayments(
      @RequestParam(required = false) PaymentStatus status,
      @RequestParam(required = false) PaymentMethod method,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate startDate,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate endDate,
      @RequestParam(required = false) String search,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    Map<String, Object> response =
        adminPaymentService.getPaymentsWithSummary(
            status, method, startDate, endDate, search, page, size);
    return ResponseEntity.ok(response);
  }

  @PatchMapping("/{id}/transfer-complete")
  @Operation(
      summary = "송금 완료 처리 (+ 선택 이체확인증/결제코드)",
      description =
          "송금 대기(SCHEDULED)·송금 중(TRANSFERRING) 계약의 활성 사이클을 송금 완료로 마킹하고 계약을 PAID 로 전이한다. "
              + "body 는 선택 — transferReceiptUrl/bigsPaymentCode 가 있으면 증빙으로 함께 저장한다(둘 다 null 이면 기존 동작).")
  public ResponseEntity<Map<String, Object>> completeTransfer(
      @PathVariable Long id,
      @RequestBody(required = false) @Valid AdminTransferCompleteRequest request) {
    String receiptUrl = request != null ? request.getTransferReceiptUrl() : null;
    String bigsCode = request != null ? request.getBigsPaymentCode() : null;
    Map<String, Object> response = adminPaymentService.completeTransfer(id, receiptUrl, bigsCode);
    return ResponseEntity.ok(response);
  }

  @PostMapping("/{id}/transfer-fail")
  @Operation(
      summary = "송금 실패 처리",
      description = "계좌 오류 등으로 송금하지 못한 결제를 실패로 표시하고, 사용자에게 계좌 확인 알림(알림톡·앱 알림)을 보낸다.")
  public ResponseEntity<Map<String, Object>> failTransfer(
      @PathVariable Long id, @RequestBody @Valid AdminTransferFailRequest request) {
    return ResponseEntity.ok(adminPaymentService.failTransfer(id, request.reason().trim()));
  }

  @PostMapping("/transfer-sheet")
  @Operation(
      summary = "빅스페이먼츠 복수이체 양식 데이터 (수기 이체용, 최대 10건)",
      description =
          "송금 대기(SCHEDULED)·송금 중(TRANSFERRING) 계약의 미송금 결제들에 대해 복수이체 양식 행(은행코드·계좌·예금주·금액·가맹점명·적요·비고)을 반환한다. "
              + "계좌번호 평문이 포함되므로 결제별로 AdminLog(PII_ACCESS) 에 기록된다.")
  public ResponseEntity<Map<String, Object>> transferSheet(
      @RequestBody @Valid AdminTransferSheetRequest request,
      @AuthenticationPrincipal AdminPrincipal principal,
      HttpServletRequest httpRequest) {
    return ResponseEntity.ok(
        adminPaymentService.buildTransferSheet(
            request.paymentIds(),
            principal != null ? principal.getUsername() : null,
            AdminAuditController.resolveClientIp(httpRequest),
            httpRequest.getHeader("User-Agent")));
  }

  @PostMapping("/{id}/transfer/register")
  @Operation(
      summary = "빅스페이먼츠 이체 등록 (지급대행 API)",
      description =
          "TRANSFERRING 상태 계약의 활성 결제에 대해 임대인 이체를 빅스에 등록한다. 등록은 저장 단계이며 "
              + "실제 이체 결과는 웹훅으로 확정되어 자동으로 송금완료 처리+확인증 첨부된다. "
              + "bigs.* 미설정(업체 확정 전) 상태에서는 503 TRANSFER_NOT_CONFIGURED.")
  public ResponseEntity<Map<String, Object>> registerTransfer(
      @PathVariable Long id, @RequestBody(required = false) AdminTransferRegisterRequest request) {
    return ResponseEntity.ok(
        adminPaymentService.registerTransfer(id, request != null ? request.operator() : null));
  }

  @PostMapping("/{id}/transfer/release")
  @Operation(
      summary = "빅스 이체 등록 해제",
      description =
          "빅스 관리 화면에서 삭제한 일반 이체 등록 건의 추적 상태를 CANCELED 로 바꿔 재등록할 수 있게 한다. "
              + "빅스에는 요청을 보내지 않으며, 예약 이체는 대상이 아니다. 해제할 건이 없으면 409 TRANSFER_NOT_RELEASABLE.")
  public ResponseEntity<Map<String, Object>> releaseTransfer(@PathVariable Long id) {
    return ResponseEntity.ok(adminPaymentService.releaseTransfer(id));
  }

  @GetMapping("/transfer/operators")
  @Operation(
      summary = "빅스 이체 요청자(TA 사용자) 목록",
      description = "이체 등록 시 고를 수 있는 요청자 이름과 연동 활성 여부를 반환한다. 사용자 ID 자체는 내려주지 않는다.")
  public ResponseEntity<Map<String, Object>> transferOperators() {
    return ResponseEntity.ok(adminPaymentService.transferOperators());
  }

  @GetMapping("/{id}/receipt-upload-url")
  @Operation(
      summary = "이체확인증 업로드용 Presigned URL 발급",
      description =
          "계약서 업로드와 동일 패턴 — uploadUrl 로 파일을 직접 PUT 하고 받은 fileUrl 을 transfer-complete/receipt 에 전달한다.")
  public ResponseEntity<Map<String, Object>> receiptUploadUrl(
      @PathVariable Long id, @RequestParam(required = false) String fileName) {
    Map<String, Object> response = adminPaymentService.getReceiptUploadUrl(id, fileName);
    return ResponseEntity.ok(response);
  }

  @PatchMapping("/{id}/receipt")
  @Operation(
      summary = "이체확인증/결제코드 나중 첨부(교체)",
      description = "이미 송금완료된 결제에도 증빙을 세팅/교체한다. transferReceiptUrl/bigsPaymentCode 중 최소 하나 필요.")
  public ResponseEntity<Map<String, Object>> attachReceipt(
      @PathVariable Long id, @RequestBody @Valid AdminReceiptAttachRequest request) {
    Map<String, Object> response =
        adminPaymentService.attachReceipt(
            id, request.getTransferReceiptUrl(), request.getBigsPaymentCode());
    return ResponseEntity.ok(response);
  }

  @GetMapping("/{id}/receipt-url")
  @Operation(
      summary = "이체확인증 열람용 단기 서명 URL 발급 (+ 열람 감사 로그)",
      description = "계약서 파일 열람 패턴 그대로 — 만료형 OCI 읽기 PAR 을 발급하고 누가 열람했는지 AdminLog 에 남긴다. 증빙 없으면 404.")
  public ResponseEntity<Map<String, Object>> receiptUrl(@PathVariable Long id) {
    Map<String, Object> response = adminPaymentService.getReceiptUrl(id);
    return ResponseEntity.ok(response);
  }
}
