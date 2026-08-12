package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.domain.v1.admin.dto.DashboardStatsResponse;
import com.easyrent.backend.domain.v1.admin.service.AdminDashboardService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/dashboard")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "관리자 - 대시보드", description = "관리자 대시보드 API")
@SecurityRequirement(name = "JWT")
public class AdminDashboardController {

  private final AdminDashboardService adminDashboardService;

  @GetMapping("/stats")
  @Operation(summary = "대시보드 통계", description = "사용자 수, 계약 수, 결제 수 등 대시보드 통계 조회")
  public ResponseEntity<DashboardStatsResponse> getStats() {
    DashboardStatsResponse response = adminDashboardService.getStats();
    return ResponseEntity.ok(response);
  }
}
