package com.easyrent.backend.domain.v1.moneycalc.controller;

import com.easyrent.backend.domain.v1.moneycalc.dto.MoneyCalcLoadCandidateResponse;
import com.easyrent.backend.domain.v1.moneycalc.dto.MoneyCalcRecordSummaryResponse;
import com.easyrent.backend.domain.v1.moneycalc.dto.MoneyCalcReportResponse;
import com.easyrent.backend.domain.v1.moneycalc.dto.MoneyCalcSaveRequest;
import com.easyrent.backend.domain.v1.moneycalc.dto.SavingsProductResponse;
import com.easyrent.backend.domain.v1.moneycalc.service.MoneyCalcService;
import com.easyrent.backend.global.common.MessageResponse;
import com.easyrent.backend.global.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 돈 계산기 - 월별 계산 저장/조회/삭제, 월세·관리비 불러오기 */
@RestController
@RequestMapping("/api/v1/moneycalc")
@RequiredArgsConstructor
@Tag(name = "돈 계산기", description = "월별 계산 저장/조회 및 리포트 API")
public class MoneyCalcController {

  private final MoneyCalcService moneyCalcService;

  @PostMapping("/records")
  @Operation(
      summary = "계산 저장(upsert) + 리포트",
      description = "같은 yearMonth면 덮어쓰기. 응답에 입력값 echo와 룰 기반 리포트 포함")
  public ResponseEntity<MoneyCalcReportResponse> save(
      @AuthenticationPrincipal UserPrincipal userPrincipal,
      @Valid @RequestBody MoneyCalcSaveRequest body) {
    return ResponseEntity.ok(moneyCalcService.saveOrUpdate(userPrincipal.getId(), body));
  }

  @GetMapping("/records")
  @Operation(summary = "내 월별 기록 목록", description = "최신 월부터 정렬")
  public ResponseEntity<List<MoneyCalcRecordSummaryResponse>> list(
      @AuthenticationPrincipal UserPrincipal userPrincipal) {
    return ResponseEntity.ok(moneyCalcService.getRecords(userPrincipal.getId()));
  }

  @GetMapping("/records/{yearMonth}")
  @Operation(summary = "특정 월 상세", description = "전체 입력 + 리포트")
  public ResponseEntity<MoneyCalcReportResponse> detail(
      @AuthenticationPrincipal UserPrincipal userPrincipal, @PathVariable String yearMonth) {
    return ResponseEntity.ok(moneyCalcService.getRecord(userPrincipal.getId(), yearMonth));
  }

  @DeleteMapping("/records/{yearMonth}")
  @Operation(summary = "특정 월 기록 삭제")
  public ResponseEntity<MessageResponse> delete(
      @AuthenticationPrincipal UserPrincipal userPrincipal, @PathVariable String yearMonth) {
    moneyCalcService.delete(userPrincipal.getId(), yearMonth);
    return ResponseEntity.ok(new MessageResponse("OK"));
  }

  @GetMapping("/savings")
  @Operation(
      summary = "적금 상품 추천 목록",
      description =
          "금융감독원 금융상품통합비교공시 OpenAPI 기반 적금 상품. "
              + "term(개월) 필터, sort=baseRate|maxRate, limit 지원. 인증키 미설정 시 빈 리스트")
  public ResponseEntity<List<SavingsProductResponse>> savings(
      @Parameter(description = "만기(개월). 0 또는 미전송 시 전체") @RequestParam(required = false)
          Integer term,
      @Parameter(description = "baseRate(기본금리) 또는 maxRate(우대금리)") @RequestParam(required = false)
          String sort,
      @Parameter(description = "최대 개수 (기본 20, 최대 100)") @RequestParam(required = false)
          Integer limit) {
    return ResponseEntity.ok(moneyCalcService.getSavings(term, sort, limit));
  }

  @GetMapping("/load-candidates")
  @Operation(
      summary = "월세/관리비 불러오기 후보",
      description = "type=rent 또는 type=maintenance. 사용자의 ACTIVE 계약에서 금액이 양수인 항목만 반환")
  public ResponseEntity<List<MoneyCalcLoadCandidateResponse>> loadCandidates(
      @AuthenticationPrincipal UserPrincipal userPrincipal,
      @Parameter(description = "rent | maintenance", required = true) @RequestParam String type) {
    return ResponseEntity.ok(moneyCalcService.getLoadCandidates(userPrincipal.getId(), type));
  }
}
