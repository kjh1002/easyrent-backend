package com.easyrent.backend.domain.v1.home.controller;

import com.easyrent.backend.domain.v1.home.dto.BenefitResponse;
import com.easyrent.backend.domain.v1.home.service.HomeBenefitService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "홈 - 혜택", description = "홈 화면 혜택 관련 API")
@RestController
@RequestMapping("/api/v1/public/home")
@RequiredArgsConstructor
public class HomeBenefitController {

  private final HomeBenefitService homeBenefitService;
  private final com.easyrent.backend.domain.v1.payment.service.PreSettlementService
      preSettlementService;

  @Operation(summary = "혜택 목록 조회", description = "홈 화면에 표시할 활성화된 혜택 목록을 조회합니다.")
  /** 운영 스위치 — 화면이 꺼진 기능의 안내 문구를 숨기는 데 쓴다. */
  @GetMapping("/features")
  public java.util.Map<String, Object> features() {
    return java.util.Map.of(
        "preSettlementEnabled",
        preSettlementService.isEnabled(),
        "earliestDueDate",
        preSettlementService.earliestDueDate(java.time.LocalDate.now()).toString());
  }

  @GetMapping("/benefits")
  public ResponseEntity<List<BenefitResponse>> getBenefits() {
    List<BenefitResponse> benefits = homeBenefitService.getActiveBenefits();
    return ResponseEntity.ok(benefits);
  }
}
