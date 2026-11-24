package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.domain.v1.admin.entity.AdminAccount;
import com.easyrent.backend.domain.v1.admin.entity.AdminRole;
import com.easyrent.backend.domain.v1.admin.repository.ComplexRepository;
import com.easyrent.backend.domain.v1.admin.service.AdminAuthService;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.security.AdminPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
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
  private final ComplexRepository complexRepository;

  @GetMapping
  @Operation(summary = "관리자 계정 목록")
  public List<Map<String, Object>> list() {
    return adminAuthService.listAdmins().stream()
        .map(
            a -> {
              Map<String, Object> m = AdminAuthController.adminSummary(a);
              m.put("enabled", a.isEnabled());
              m.put("lastLoginAt", a.getLastLoginAt());
              return m;
            })
        .toList();
  }

  @PostMapping
  @Operation(summary = "관리자 계정 생성")
  public Map<String, Object> create(@RequestBody CreateRequest req) {
    requirePassword(req.getPassword());
    if (isBlank(req.getUsername()) || isBlank(req.getName())) {
      throw new CustomException(ErrorCode.INVALID_INPUT);
    }
    AdminAccount created =
        adminAuthService.createAdmin(
            req.getUsername(), req.getPassword(), req.getName(), AdminRole.valueOf(req.getRole()));
    if (req.getComplexId() != null) {
      assignComplex(created.getId(), req.getComplexId());
    }
    return AdminAuthController.adminSummary(adminAuthService.get(created.getId()));
  }

  @PatchMapping("/{id}/complex")
  @Operation(summary = "담당 단지 지정 — 조회 전용 관리자가 볼 수 있는 단지")
  public Map<String, Object> updateComplex(@PathVariable Long id, @RequestBody ComplexRequest req) {
    assignComplex(id, req.getComplexId());
    Map<String, Object> body = new java.util.HashMap<>();
    body.put("id", id);
    body.put("complexId", req.getComplexId());
    return body;
  }

  private void assignComplex(Long adminId, Long complexId) {
    if (complexId != null && !complexRepository.existsById(complexId)) {
      throw new CustomException(ErrorCode.RESOURCE_NOT_FOUND);
    }
    adminAuthService.assignComplex(adminId, complexId);
  }

  @PatchMapping("/{id}/role")
  @Operation(summary = "역할 변경")
  public Map<String, Object> updateRole(
      @AuthenticationPrincipal AdminPrincipal principal,
      @PathVariable Long id,
      @RequestBody RoleRequest req) {
    rejectSelf(principal, id);
    adminAuthService.updateRole(id, AdminRole.valueOf(req.getRole()));
    return Map.of("id", id, "role", req.getRole());
  }

  @PatchMapping("/{id}/enabled")
  @Operation(summary = "계정 활성/비활성")
  public Map<String, Object> setEnabled(
      @AuthenticationPrincipal AdminPrincipal principal,
      @PathVariable Long id,
      @RequestBody EnabledRequest req) {
    rejectSelf(principal, id);
    adminAuthService.setEnabled(id, req.isEnabled());
    return Map.of("id", id, "enabled", req.isEnabled());
  }

  @PostMapping("/{id}/reset-password")
  @Operation(summary = "비밀번호 초기화")
  public Map<String, Object> resetPassword(
      @PathVariable Long id, @RequestBody ResetPasswordRequest req) {
    requirePassword(req.getNewPassword());
    adminAuthService.resetPassword(id, req.getNewPassword());
    return Map.of("id", id, "message", "비밀번호가 초기화되었습니다.");
  }

  /** 자기 계정의 권한을 낮추거나 계정을 꺼서 최고 관리자가 사라지는 일을 막는다. */
  private static void rejectSelf(AdminPrincipal principal, Long id) {
    if (principal != null && id.equals(principal.getId())) {
      throw new CustomException(ErrorCode.INVALID_INPUT);
    }
  }

  private static void requirePassword(String password) {
    if (password == null || password.length() < 8) {
      throw new CustomException(ErrorCode.INVALID_INPUT);
    }
  }

  private static boolean isBlank(String s) {
    return s == null || s.isBlank();
  }

  @Getter
  public static class CreateRequest {
    @NotBlank private String username;
    @NotBlank private String password;
    @NotBlank private String name;
    @NotBlank private String role; // SUPER_ADMIN | OPERATOR | VIEWER
    private Long complexId;
  }

  @Getter
  public static class ComplexRequest {
    private Long complexId;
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
