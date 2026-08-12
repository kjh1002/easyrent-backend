package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.domain.v1.admin.dto.AdminRefundApproveRequest;
import com.easyrent.backend.domain.v1.admin.dto.AdminRefundRejectRequest;
import com.easyrent.backend.domain.v1.admin.service.AdminRefundService;
import com.easyrent.backend.domain.v1.payment.entity.Refund;
import com.easyrent.backend.domain.v1.payment.entity.Refund.RefundStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/refunds")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "관리자 - 환불", description = "관리자 환불 관리 API")
@SecurityRequirement(name = "JWT")
public class AdminRefundController {

  private final AdminRefundService adminRefundService;

  @GetMapping
  @Operation(summary = "환불 목록", description = "환불 요청 목록 조회")
  public ResponseEntity<Page<Refund>> getRefunds(
      @RequestParam(required = false) RefundStatus status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    Page<Refund> response = adminRefundService.getRefunds(status, page, size);
    return ResponseEntity.ok(response);
  }

  @PostMapping("/{id}/approve")
  @Operation(summary = "환불 승인", description = "환불 승인")
  public ResponseEntity<Map<String, Object>> approveRefund(
      @PathVariable Long id, @RequestBody AdminRefundApproveRequest request) {
    Map<String, Object> response = adminRefundService.approveRefund(id, request);
    return ResponseEntity.ok(response);
  }

  @PostMapping("/{id}/reject")
  @Operation(summary = "환불 거부", description = "환불 거부")
  public ResponseEntity<Map<String, Object>> rejectRefund(
      @PathVariable Long id, @RequestBody AdminRefundRejectRequest request) {
    Map<String, Object> response = adminRefundService.rejectRefund(id, request);
    return ResponseEntity.ok(response);
  }
}
