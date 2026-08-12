package com.easyrent.backend.domain.v1.gasbill.controller;

import com.easyrent.backend.domain.v1.gasbill.dto.GasBillRecordResponse;
import com.easyrent.backend.domain.v1.gasbill.dto.GasBillSaveRequest;
import com.easyrent.backend.domain.v1.gasbill.service.GasBillService;
import com.easyrent.backend.global.common.MessageResponse;
import com.easyrent.backend.global.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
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
import org.springframework.web.bind.annotation.RestController;

/** 가스비 예측 - 직전 3개월 입력 → 다음 달 예측 + 저장/조회 */
@RestController
@RequestMapping("/api/v1/gasbill")
@RequiredArgsConstructor
@Tag(name = "가스비 예측", description = "직전 3개월 입력 → 다음 달 예측 API")
public class GasBillController {

  private final GasBillService gasBillService;

  @PostMapping("/records")
  @Operation(summary = "예측 저장", description = "직전 3개월 가스비를 받아 다음 달 예측값을 계산하여 저장")
  public ResponseEntity<GasBillRecordResponse> save(
      @AuthenticationPrincipal UserPrincipal userPrincipal,
      @Valid @RequestBody GasBillSaveRequest body) {
    return ResponseEntity.ok(gasBillService.save(userPrincipal.getId(), body));
  }

  @GetMapping("/records/latest")
  @Operation(summary = "최신 record", description = "BannerGasBill / GraphGasBill 용. 없으면 404")
  public ResponseEntity<GasBillRecordResponse> latest(
      @AuthenticationPrincipal UserPrincipal userPrincipal) {
    return ResponseEntity.ok(gasBillService.getLatest(userPrincipal.getId()));
  }

  @GetMapping("/records")
  @Operation(summary = "내 기록 목록", description = "HistoryGasBill 누적 카드 용 (최신순)")
  public ResponseEntity<List<GasBillRecordResponse>> list(
      @AuthenticationPrincipal UserPrincipal userPrincipal) {
    return ResponseEntity.ok(gasBillService.list(userPrincipal.getId()));
  }

  @DeleteMapping("/records/{id}")
  @Operation(summary = "기록 삭제")
  public ResponseEntity<MessageResponse> delete(
      @AuthenticationPrincipal UserPrincipal userPrincipal, @PathVariable Long id) {
    gasBillService.delete(userPrincipal.getId(), id);
    return ResponseEntity.ok(new MessageResponse("OK"));
  }
}
