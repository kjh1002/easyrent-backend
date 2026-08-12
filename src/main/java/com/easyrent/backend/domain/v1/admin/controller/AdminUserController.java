package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.domain.v1.admin.dto.AdminDeletedUserResponse;
import com.easyrent.backend.domain.v1.admin.dto.AdminForceWithdrawRequest;
import com.easyrent.backend.domain.v1.admin.dto.AdminUserDetailResponse;
import com.easyrent.backend.domain.v1.admin.dto.AdminUserListResponse;
import com.easyrent.backend.domain.v1.admin.service.AdminUserService;
import com.easyrent.backend.domain.v1.user.service.DormancyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/users")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "관리자 - 사용자", description = "관리자 사용자 관리 API")
@SecurityRequirement(name = "JWT")
public class AdminUserController {

  private final AdminUserService adminUserService;
  private final DormancyService dormancyService;

  @GetMapping
  @Operation(summary = "사용자 목록", description = "전체 사용자 목록 조회")
  public ResponseEntity<Page<AdminUserListResponse>> getUsers(
      @RequestParam(required = false) String search,
      @RequestParam(required = false) String provider,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    Page<AdminUserListResponse> response = adminUserService.getUsers(search, provider, page, size);
    return ResponseEntity.ok(response);
  }

  @GetMapping("/deleted")
  @Operation(summary = "삭제된 사용자", description = "탈퇴한 사용자 목록 조회")
  public ResponseEntity<Page<AdminDeletedUserResponse>> getDeletedUsers(
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    Page<AdminDeletedUserResponse> response = adminUserService.getDeletedUsers(page, size);
    return ResponseEntity.ok(response);
  }

  @GetMapping("/{id}")
  @Operation(summary = "사용자 상세", description = "사용자 상세 조회 (계약/결제 내역 포함)")
  public ResponseEntity<AdminUserDetailResponse> getUserDetail(@PathVariable Long id) {
    AdminUserDetailResponse response = adminUserService.getUserDetail(id);
    return ResponseEntity.ok(response);
  }

  @PostMapping("/{id}/restore")
  @Operation(summary = "사용자 복구", description = "탈퇴한 사용자 복구")
  public ResponseEntity<Map<String, Object>> restoreUser(@PathVariable Long id) {
    Map<String, Object> response = adminUserService.restoreUser(id);
    return ResponseEntity.ok(response);
  }

  @DeleteMapping("/{id}")
  @Operation(summary = "사용자 강제 탈퇴", description = "관리자가 사용자를 강제 탈퇴 처리")
  public ResponseEntity<Map<String, Object>> forceWithdraw(
      @PathVariable Long id, @RequestBody @Valid AdminForceWithdrawRequest request) {
    Map<String, Object> response = adminUserService.forceWithdraw(id, request);
    return ResponseEntity.ok(response);
  }

  @PostMapping("/dormancy/run")
  @Operation(
      summary = "휴면 처리 수동 실행",
      description = "휴면 예정 안내 + 휴면 전환 즉시 실행. 스케줄러를 기다리지 않고 운영자가 직접 트리거.")
  public ResponseEntity<Map<String, Object>> runDormancy() {
    int notified = dormancyService.sendDormancyNotices();
    int converted = dormancyService.convertToDormant();
    return ResponseEntity.ok(Map.of("notified", notified, "converted", converted));
  }
}
