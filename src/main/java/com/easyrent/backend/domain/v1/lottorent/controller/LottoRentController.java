package com.easyrent.backend.domain.v1.lottorent.controller;

import com.easyrent.backend.domain.v1.lottorent.dto.LineLikeBatchRequest;
import com.easyrent.backend.domain.v1.lottorent.dto.LineLikeRequest;
import com.easyrent.backend.domain.v1.lottorent.dto.LottoDateSummaryResponse;
import com.easyrent.backend.domain.v1.lottorent.dto.LottoLineResponse;
import com.easyrent.backend.domain.v1.lottorent.dto.LottoRoundResponse;
import com.easyrent.backend.domain.v1.lottorent.service.LottoRentService;
import com.easyrent.backend.global.common.MessageResponse;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 월세 로또 - AI 번호 추천 생성/저장/조회 */
@RestController
@RequestMapping("/api/v1/lotto")
@RequiredArgsConstructor
@Tag(name = "월세 로또", description = "AI 번호 추천 생성·저장 API")
public class LottoRentController {

  private final LottoRentService lottoRentService;

  @PostMapping("/rounds")
  @Operation(summary = "회차 생성", description = "5줄(6번호 + 보너스)을 서버에서 생성하여 저장 후 반환")
  public ResponseEntity<LottoRoundResponse> createRound(
      @AuthenticationPrincipal UserPrincipal userPrincipal) {
    LottoRoundResponse response = lottoRentService.createRound(userPrincipal.getId());
    return ResponseEntity.ok(response);
  }

  @GetMapping("/rounds")
  @Operation(summary = "날짜별 회차 조회", description = "date(YYYY-MM-DD) 기준 내 회차 목록 (시간 오름차순)")
  public ResponseEntity<List<LottoRoundResponse>> getRoundsByDate(
      @AuthenticationPrincipal UserPrincipal userPrincipal,
      @Parameter(description = "조회 날짜 (YYYY-MM-DD)", required = true) @RequestParam("date")
          String date) {
    LocalDate parsed;
    try {
      parsed = LocalDate.parse(date);
    } catch (DateTimeParseException e) {
      throw new CustomException(ErrorCode.INVALID_LOTTO_DATE);
    }
    return ResponseEntity.ok(lottoRentService.getRoundsByDate(userPrincipal.getId(), parsed));
  }

  @GetMapping("/saved")
  @Operation(summary = "저장된 줄 조회", description = "liked=true 인 줄만 회차별로 묶어 최신순 반환")
  public ResponseEntity<List<LottoRoundResponse>> getSaved(
      @AuthenticationPrincipal UserPrincipal userPrincipal) {
    return ResponseEntity.ok(lottoRentService.getSavedRounds(userPrincipal.getId()));
  }

  @GetMapping("/dates")
  @Operation(summary = "날짜별 생성 횟수 요약", description = "이전 추천 기록 목록용. 최신 날짜 순")
  public ResponseEntity<List<LottoDateSummaryResponse>> getDateSummaries(
      @AuthenticationPrincipal UserPrincipal userPrincipal) {
    return ResponseEntity.ok(lottoRentService.getDateSummaries(userPrincipal.getId()));
  }

  @PatchMapping("/lines/{lineId}/like")
  @Operation(summary = "줄 저장 토글 (단건)", description = "{ liked: true } 면 저장, false 면 저장 해제")
  public ResponseEntity<LottoLineResponse> updateLike(
      @AuthenticationPrincipal UserPrincipal userPrincipal,
      @PathVariable Long lineId,
      @Valid @RequestBody LineLikeRequest body) {
    return ResponseEntity.ok(
        lottoRentService.updateLineLike(userPrincipal.getId(), lineId, body.getLiked()));
  }

  @PatchMapping("/lines/like")
  @Operation(
      summary = "줄 저장 토글 (배치)",
      description = "전체 저장/해제, 페이지 이탈 시 모아 보내는 용도. updates 중 하나라도 소유 위반이면 전체 거부")
  public ResponseEntity<MessageResponse> updateLikesBatch(
      @AuthenticationPrincipal UserPrincipal userPrincipal,
      @Valid @RequestBody LineLikeBatchRequest body) {
    lottoRentService.updateLinesLikeBatch(userPrincipal.getId(), body);
    return ResponseEntity.ok(new MessageResponse("OK"));
  }

  @DeleteMapping("/lines/{lineId}/like")
  @Operation(summary = "줄 저장 해제 (단건 헬퍼)", description = "PATCH { liked: false } 와 동일")
  public ResponseEntity<MessageResponse> removeLike(
      @AuthenticationPrincipal UserPrincipal userPrincipal, @PathVariable Long lineId) {
    lottoRentService.updateLineLike(userPrincipal.getId(), lineId, false);
    return ResponseEntity.ok(new MessageResponse("OK"));
  }
}
