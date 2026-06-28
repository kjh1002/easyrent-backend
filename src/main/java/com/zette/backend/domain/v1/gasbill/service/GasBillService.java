package com.zette.backend.domain.v1.gasbill.service;

import com.zette.backend.domain.v1.gasbill.dto.GasBillRecordResponse;
import com.zette.backend.domain.v1.gasbill.dto.GasBillSaveRequest;
import com.zette.backend.domain.v1.gasbill.dto.GraphPoint;
import com.zette.backend.domain.v1.gasbill.entity.GasBillRecord;
import com.zette.backend.domain.v1.gasbill.repository.GasBillRecordRepository;
import com.zette.backend.domain.v1.user.entity.User;
import com.zette.backend.domain.v1.user.repository.UserRepository;
import com.zette.backend.global.exception.CustomException;
import com.zette.backend.global.exception.ErrorCode;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class GasBillService {

  private static final DateTimeFormatter YM_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM");

  private final GasBillRecordRepository repository;
  private final UserRepository userRepository;
  private final GasBillPredictor predictor;
  private final GasBillGeminiInsightService geminiInsightService;

  @Transactional
  public GasBillRecordResponse save(Long userId, GasBillSaveRequest req) {
    YearMonth m3 = parseMonth(req.getMonth3());
    String predictedMonth = m3.plusMonths(1).format(YM_FORMATTER);

    GasBillPredictor.Result predicted =
        predictor.predict(
            new GasBillPredictor.Input(
                req.getMonth1(),
                req.getAmount1(),
                req.getMonth2(),
                req.getAmount2(),
                req.getMonth3(),
                req.getAmount3()));

    LocalDateTime now = LocalDateTime.now();
    LocalDateTime dayStart = now.toLocalDate().atStartOfDay();
    LocalDateTime dayEnd = dayStart.plusDays(1);

    // 같은 날짜에 이미 record 가 있으면 in-place 갱신, 없으면 신규 생성
    Optional<GasBillRecord> existing =
        repository.findFirstByUserIdAndRecordedAtBetweenOrderByRecordedAtDesc(
            userId, dayStart, dayEnd);

    GasBillRecord record;
    if (existing.isPresent()) {
      record = existing.get();
      record.update(
          req.getMonth1(),
          req.getAmount1(),
          req.getMonth2(),
          req.getAmount2(),
          req.getMonth3(),
          req.getAmount3(),
          predictedMonth,
          predicted.predictedAmount(),
          now);
    } else {
      User user =
          userRepository
              .findByIdAndDeletedFalse(userId)
              .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));
      record =
          repository.save(
              GasBillRecord.builder()
                  .user(user)
                  .inputMonth1(req.getMonth1())
                  .amount1(req.getAmount1())
                  .inputMonth2(req.getMonth2())
                  .amount2(req.getAmount2())
                  .inputMonth3(req.getMonth3())
                  .amount3(req.getAmount3())
                  .predictedMonth(predictedMonth)
                  .predictedAmount(predicted.predictedAmount())
                  .recordedAt(now)
                  .build());
    }

    // 저장/갱신 시 1회만 Gemini로 절약 팁 생성 후 캐시(줄바꿈 join). 실패 시 조용히 폴백(null).
    geminiInsightService
        .generateTips(
            new GasBillGeminiInsightService.InsightInput(
                record.getInputMonth1(),
                record.getAmount1(),
                record.getInputMonth2(),
                record.getAmount2(),
                record.getInputMonth3(),
                record.getAmount3(),
                record.getPredictedMonth(),
                record.getPredictedAmount(),
                record.getPredictedAmount() - record.getAmount3()))
        .ifPresent(tips -> record.applyAiTips(String.join("\n", tips)));

    return toResponse(record);
  }

  public GasBillRecordResponse getLatest(Long userId) {
    GasBillRecord record =
        repository
            .findFirstByUserIdOrderByRecordedAtDesc(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.GAS_BILL_RECORD_NOT_FOUND));
    return toResponse(record);
  }

  public List<GasBillRecordResponse> list(Long userId) {
    // 예측 대상 월(predicted_month)별 최신 1건만 노출.
    // 같은 월에 대해 여러 번 입력했다면 가장 마지막 입력만 카드로 보임 (최신 입력 = MAX(id))
    return repository.findLatestPerPredictedMonthByUserId(userId).stream()
        .map(this::toResponse)
        .toList();
  }

  @Transactional
  public void delete(Long userId, Long recordId) {
    GasBillRecord record =
        repository
            .findByIdAndUserId(recordId, userId)
            .orElseThrow(() -> new CustomException(ErrorCode.GAS_BILL_RECORD_NOT_FOUND));
    repository.delete(record);
  }

  // --- 매핑 ---

  private GasBillRecordResponse toResponse(GasBillRecord r) {
    long diff = r.getPredictedAmount() - r.getAmount3();
    List<GraphPoint> graph =
        List.of(
            point(r.getInputMonth1(), r.getAmount1(), false),
            point(r.getInputMonth2(), r.getAmount2(), false),
            point(r.getInputMonth3(), r.getAmount3(), false),
            point(r.getPredictedMonth(), r.getPredictedAmount(), true));

    return GasBillRecordResponse.builder()
        .id(r.getId())
        .recordedAt(r.getRecordedAt())
        .month1(r.getInputMonth1())
        .amount1(r.getAmount1())
        .month2(r.getInputMonth2())
        .amount2(r.getAmount2())
        .month3(r.getInputMonth3())
        .amount3(r.getAmount3())
        .predictedMonth(r.getPredictedMonth())
        .predictedAmount(r.getPredictedAmount())
        .diffFromLast(diff)
        .tips(splitTips(r.getAiTips()))
        .graph(graph)
        .build();
  }

  /** 저장된 팁(줄바꿈 join)을 리스트로. 없으면 null → 프론트가 기본 팁으로 폴백. */
  private static List<String> splitTips(String joined) {
    if (joined == null || joined.isBlank()) return null;
    List<String> tips =
        java.util.Arrays.stream(joined.split("\n"))
            .map(String::trim)
            .filter(s -> !s.isEmpty())
            .toList();
    return tips.isEmpty() ? null : tips;
  }

  private static GraphPoint point(String yyyymm, long value, boolean predicted) {
    String label = yyyymm == null ? "" : yyyymm.replace('-', '.');
    return GraphPoint.builder().label(label).value(value).predicted(predicted).build();
  }

  private static YearMonth parseMonth(String yyyymm) {
    try {
      return YearMonth.parse(yyyymm, YM_FORMATTER);
    } catch (Exception e) {
      throw new CustomException(ErrorCode.INVALID_GAS_BILL_MONTH);
    }
  }
}
