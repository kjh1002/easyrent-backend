package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.domain.v1.admin.entity.AdminRole;
import com.easyrent.backend.domain.v1.admin.service.AdminAuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 관리자 계정 관리 — SUPER_ADMIN 전용(RBAC). */
@RestController
@RequestMapping("/api/v1/admin/accounts")
@RequiredArgsConstructor
@PreAuthorize("hasRole('SUPER_ADMIN')")
@Tag(name = "관리자 계정 관리", description = "관리자 계정 생성/역할/활성화 (SUPER_ADMIN)")
public class AdminAccountController {

  private final AdminAuthService adminAuthService;

  @GetMapping
  @Operation(summary = "관리자 계정 목록")
  public List<Map<String, Object>> list() {
    return adminAuthService.listAdmins().stream().map(AdminAuthController::adminSummary).toList();
  }

  @PostMapping
  @Operation(summary = "관리자 계정 생성")
  public Map<String, Object> create(@RequestBody CreateRequest req) {
    return AdminAuthController.adminSummary(
        adminAuthService.createAdmin(
            req.getUsername(), req.getPassword(), req.getName(), AdminRole.valueOf(req.getRole())));
  }

  @PatchMapping("/{id}/role")
  @Operation(summary = "역할 변경")
  public Map<String, Object> updateRole(@PathVariable Long id, @RequestBody RoleRequest req) {
    adminAuthService.updateRole(id, AdminRole.valueOf(req.getRole()));
    return Map.of("id", id, "role", req.getRole());
  }

  @PatchMapping("/{id}/enabled")
  @Operation(summary = "계정 활성/비활성")
  public Map<String, Object> setEnabled(@PathVariable Long id, @RequestBody EnabledRequest req) {
    adminAuthService.setEnabled(id, req.isEnabled());
    return Map.of("id", id, "enabled", req.isEnabled());
  }

  @PostMapping("/{id}/reset-password")
  @Operation(summary = "비밀번호 초기화")
  public Map<String, Object> resetPassword(
      @PathVariable Long id, @RequestBody ResetPasswordRequest req) {
    adminAuthService.resetPassword(id, req.getNewPassword());
    return Map.of("id", id, "message", "비밀번호가 초기화되었습니다.");
  }

  @Getter
  public static class CreateRequest {
    @NotBlank private String username;
    @NotBlank private String password;
    @NotBlank private String name;
    @NotBlank private String role; // SUPER_ADMIN | OPERATOR | VIEWER
  }

  @Getter
  public static class RoleRequest {
    @NotBlank private String role;
  }

  @Getter
  public static class EnabledRequest {
    private boolean enabled;
  }

  @Getter
  public static class ResetPasswordRequest {
    @NotBlank private String newPassword;
  }
}
