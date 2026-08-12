package com.easyrent.backend.domain.v1.coupon.controller;

import com.easyrent.backend.domain.v1.coupon.dto.CouponListResponse;
import com.easyrent.backend.domain.v1.coupon.dto.CouponPageResponse;
import com.easyrent.backend.domain.v1.coupon.dto.CouponValidateRequest;
import com.easyrent.backend.domain.v1.coupon.dto.CouponValidateResponse;
import com.easyrent.backend.domain.v1.coupon.entity.UserCoupon.UserCouponStatus;
import com.easyrent.backend.domain.v1.coupon.service.CouponService;
import com.easyrent.backend.global.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 사용자 쿠폰 API - 목록/상세 조회, 검증, 사용 */
@RestController
@RequestMapping("/api/v1/coupons")
@RequiredArgsConstructor
@Tag(name = "쿠폰", description = "쿠폰 API")
public class CouponController {

  private final CouponService couponService;

  @Operation(summary = "쿠폰 목록 조회", description = "내 보유 쿠폰 목록 (상태 필터: ISSUED/USED)")
  @ApiResponse(responseCode = "200", description = "성공")
  @GetMapping
  public ResponseEntity<CouponPageResponse> getCoupons(
      @AuthenticationPrincipal UserPrincipal userPrincipal,
      @RequestParam(required = false) UserCouponStatus status) {
    CouponPageResponse response = couponService.getCoupons(userPrincipal.getId(), status);
    return ResponseEntity.ok(response);
  }

  @Operation(summary = "사용/만료된 쿠폰 조회", description = "최근 N일 이내 사용했거나 만료된 쿠폰만 조회 (기본 7일)")
  @ApiResponse(responseCode = "200", description = "성공")
  @GetMapping("/used-expired")
  public ResponseEntity<CouponPageResponse> getUsedOrExpiredCoupons(
      @AuthenticationPrincipal UserPrincipal userPrincipal,
      @RequestParam(defaultValue = "7") int withinDays) {
    CouponPageResponse response =
        couponService.getUsedOrExpiredCoupons(userPrincipal.getId(), withinDays);
    return ResponseEntity.ok(response);
  }

  @Operation(summary = "쿠폰 상세 조회", description = "내 쿠폰 상세 정보 조회")
  @ApiResponse(responseCode = "200", description = "성공")
  @GetMapping("/{id}")
  public ResponseEntity<CouponListResponse> getCouponDetail(
      @AuthenticationPrincipal UserPrincipal userPrincipal, @PathVariable Long id) {
    CouponListResponse response = couponService.getCouponDetail(userPrincipal.getId(), id);
    return ResponseEntity.ok(response);
  }

  @Operation(summary = "쿠폰 검증", description = "결제 전 쿠폰 유효성 및 할인 금액 확인")
  @ApiResponse(responseCode = "200", description = "성공")
  @PostMapping("/validate")
  public ResponseEntity<CouponValidateResponse> validateCoupon(
      @AuthenticationPrincipal UserPrincipal userPrincipal,
      @RequestBody @Valid CouponValidateRequest request) {
    CouponValidateResponse response = couponService.validateCoupon(userPrincipal.getId(), request);
    return ResponseEntity.ok(response);
  }
}
