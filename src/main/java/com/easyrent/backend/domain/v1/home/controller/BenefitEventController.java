package com.easyrent.backend.domain.v1.home.controller;

import com.easyrent.backend.domain.v1.home.dto.BenefitEventResponse;
import com.easyrent.backend.domain.v1.home.service.BenefitEventService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Benefit Events", description = "혜택 페이지 이벤트 API")
@RestController
@RequestMapping("/api/v1/public/benefit")
@RequiredArgsConstructor
public class BenefitEventController {

  private final BenefitEventService benefitEventService;

  @Operation(summary = "혜택 이벤트 목록 조회", description = "활성화된 혜택 이벤트 목록을 표시 순서대로 조회합니다.")
  @GetMapping("/events")
  public ResponseEntity<List<BenefitEventResponse>> getBenefitEvents() {
    return ResponseEntity.ok(benefitEventService.getActiveBenefitEvents());
  }
}
