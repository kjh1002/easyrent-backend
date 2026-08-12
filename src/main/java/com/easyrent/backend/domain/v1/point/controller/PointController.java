package com.easyrent.backend.domain.v1.point.controller;

import com.easyrent.backend.domain.v1.point.dto.PointPageResponse;
import com.easyrent.backend.domain.v1.point.dto.PointUseRequest;
import com.easyrent.backend.domain.v1.point.dto.PointUseResponse;
import com.easyrent.backend.domain.v1.point.service.PointService;
import com.easyrent.backend.global.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 포인트 API - 내역 조회, 결제 시 사용 */
@RestController
@RequestMapping("/api/v1/points")
@RequiredArgsConstructor
@Tag(name = "포인트", description = "포인트 API")
public class PointController {

  private final PointService pointService;

  @Operation(summary = "포인트 내역 조회", description = "내 포인트 적립/사용 내역 조회 (페이징)")
  @ApiResponse(responseCode = "200", description = "성공")
  @GetMapping
  public ResponseEntity<PointPageResponse> getPoints(
      @AuthenticationPrincipal UserPrincipal userPrincipal,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "20") int size) {
    PointPageResponse response = pointService.getPoints(userPrincipal.getId(), page, size);
    return ResponseEntity.ok(response);
  }

  @Operation(summary = "포인트 사용", description = "결제 시 포인트 사용 (100원 단위)")
  @ApiResponse(responseCode = "200", description = "성공")
  @PostMapping("/use")
  public ResponseEntity<PointUseResponse> usePoints(
      @AuthenticationPrincipal UserPrincipal userPrincipal,
      @RequestBody @Valid PointUseRequest request) {
    PointUseResponse response = pointService.usePoints(userPrincipal.getId(), request);
    return ResponseEntity.ok(response);
  }
}
