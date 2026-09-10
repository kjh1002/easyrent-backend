package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.domain.v1.admin.dto.AdminIconResponse;
import com.easyrent.backend.domain.v1.admin.service.AdminIconService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 관리자 혜택 아이콘 선택 API - easyrent.example.com/ad/ 기반 아이콘 목록 */
@RestController
@RequestMapping("/api/v1/admin/icons")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "관리자 - 아이콘", description = "혜택 등록 시 선택 가능한 아이콘 목록")
@SecurityRequirement(name = "JWT")
public class AdminIconController {

  private final AdminIconService adminIconService;

  @GetMapping
  @Operation(
      summary = "아이콘 목록",
      description = "혜택(쿠폰) 등록 시 선택 가능한 아이콘 목록. " + "name을 AdminCouponCreateRequest.iconName에 사용")
  public ResponseEntity<List<AdminIconResponse>> getIcons() {
    List<AdminIconResponse> icons = adminIconService.getIcons();
    return ResponseEntity.ok(icons);
  }
}
