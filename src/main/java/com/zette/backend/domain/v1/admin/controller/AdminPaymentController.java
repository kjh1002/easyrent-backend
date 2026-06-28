package com.zette.backend.domain.v1.admin.controller;

import com.zette.backend.domain.v1.admin.service.AdminPaymentService;
import com.zette.backend.domain.v1.payment.entity.Payment.PaymentMethod;
import com.zette.backend.domain.v1.payment.entity.Payment.PaymentStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.LocalDate;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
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
      summary = "송금 완료 처리",
      description = "TRANSFERRING 상태 계약의 활성 사이클을 송금 완료로 마킹하고 계약을 PAID 로 전이한다.")
  public ResponseEntity<Map<String, Object>> completeTransfer(@PathVariable Long id) {
    Map<String, Object> response = adminPaymentService.completeTransfer(id);
    return ResponseEntity.ok(response);
  }
}
