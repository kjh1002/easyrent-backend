package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.domain.v1.admin.dto.AdminCouponCreateRequest;
import com.easyrent.backend.domain.v1.admin.dto.AdminCouponIssueRequest;
import com.easyrent.backend.domain.v1.admin.dto.AdminCouponUpdateRequest;
import com.easyrent.backend.domain.v1.admin.service.AdminCouponService;
import com.easyrent.backend.domain.v1.coupon.entity.Coupon;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 관리자 쿠폰 API - 생성, 목록/상세 조회, 수정, 사용자 발급 (ADMIN 전용) */
@RestController
@RequestMapping("/api/v1/admin/coupons")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "관리자 - 쿠폰", description = "관리자 쿠폰 관리 API")
@SecurityRequirement(name = "JWT")
public class AdminCouponController {

  private final AdminCouponService adminCouponService;

  @PostMapping
  @Operation(summary = "쿠폰 생성", description = "새 쿠폰 생성 (코드, 이름, 할인유형, 할인값, 유효기간 등)")
  public ResponseEntity<Coupon> createCoupon(@RequestBody @Valid AdminCouponCreateRequest request) {
    Coupon response = adminCouponService.createCoupon(request);
    return ResponseEntity.status(HttpStatus.CREATED).body(response);
  }

  @GetMapping
  @Operation(summary = "쿠폰 전체 목록", description = "전체 쿠폰 목록 조회 (페이징)")
  public ResponseEntity<Page<Coupon>> getCoupons(
      @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
    Page<Coupon> response = adminCouponService.getCoupons(page, size);
    return ResponseEntity.ok(response);
  }

  @PatchMapping("/{id}")
  @Operation(summary = "쿠폰 수정", description = "쿠폰명, 활성화 여부 수정")
  public ResponseEntity<Coupon> updateCoupon(
      @PathVariable Long id, @RequestBody @Valid AdminCouponUpdateRequest request) {
    Coupon response = adminCouponService.updateCoupon(id, request);
    return ResponseEntity.ok(response);
  }

  @PostMapping("/{id}/issue")
  @Operation(summary = "쿠폰 발급", description = "지정 사용자 ID 목록에 쿠폰 발급")
  public ResponseEntity<Map<String, Object>> issueCoupon(
      @PathVariable Long id, @RequestBody @Valid AdminCouponIssueRequest request) {
    Map<String, Object> response = adminCouponService.issueCoupon(id, request);
    return ResponseEntity.ok(response);
  }
}
