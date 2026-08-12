package com.easyrent.backend.domain.v1.moneycalc.service;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.domain.v1.moneycalc.dto.BreakdownItem;
import com.easyrent.backend.domain.v1.moneycalc.dto.MoneyCalcLoadCandidateResponse;
import com.easyrent.backend.domain.v1.moneycalc.dto.MoneyCalcRecordSummaryResponse;
import com.easyrent.backend.domain.v1.moneycalc.dto.MoneyCalcReportResponse;
import com.easyrent.backend.domain.v1.moneycalc.dto.MoneyCalcSaveRequest;
import com.easyrent.backend.domain.v1.moneycalc.dto.SavingsProductResponse;
import com.easyrent.backend.domain.v1.moneycalc.entity.MoneyCalcRecord;
import com.easyrent.backend.domain.v1.moneycalc.repository.MoneyCalcRecordRepository;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MoneyCalcService {

  /** 월세/관리비 불러오기 후보로 삼는 계약 상태. 사용자가 월세를 입력한 계약이면 노출 (DRAFT/CANCELLED 제외). */
  private static final Set<ContractStatus> LOAD_CANDIDATE_STATUSES =
      Set.of(
          ContractStatus.REGISTERED,
          ContractStatus.REVIEW_PENDING,
          ContractStatus.SCHEDULED,
          ContractStatus.TRANSFERRING,
          ContractStatus.PAID);

  private final MoneyCalcRecordRepository recordRepository;
  private final UserRepository userRepository;
  private final ContractRepository contractRepository;
  private final FssSavingProductsClient fssSavingProductsClient;
  private final MoneyCalcGeminiInsightService geminiInsightService;

  @Transactional
  public MoneyCalcReportResponse saveOrUpdate(Long userId, MoneyCalcSaveRequest req) {
    LocalDate today = LocalDate.now();
    MoneyCalcRecord record =
        recordRepository
            .findByUserIdAndYearMonth(userId, req.getYearMonth())
            .map(
                existing -> {
                  existing.update(
                      today,
                      req.getSalary(),
                      req.getRent(),
                      req.getMaintenance(),
                      req.getTransport(),
                      req.getFood(),
                      req.getInsurance(),
                      req.getCommunication(),
                      req.getSubscription(),
                      req.getSavings());
                  return existing;
                })
            .orElseGet(
                () -> {
                  User user =
                      userRepository
                          .findByIdAndDeletedFalse(userId)
                          .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));
                  return recordRepository.save(
                      MoneyCalcRecord.builder()
                          .user(user)
                          .yearMonth(req.getYearMonth())
                          .recordedAt(today)
                          .salary(req.getSalary())
                          .rent(req.getRent())
                          .maintenance(req.getMaintenance())
                          .transport(req.getTransport())
                          .food(req.getFood())
                          .insurance(req.getInsurance())
                          .communication(req.getCommunication())
                          .subscription(req.getSubscription())
                          .savings(req.getSavings())
                          .build());
                });

    // 저장(또는 upsert) 시 1회만 Gemini로 인사이트 생성 후 캐시. 실패 시 폴백.
    populateAiInsight(record);

    return buildReport(record);
  }

  /** Gemini 호출 → 성공 시 record에 캐시. 실패는 조용히 폴백 (rule-based 사용). */
  private void populateAiInsight(MoneyCalcRecord r) {
    long fixed = fixedAmount(r);
    long variable = r.getTransport() + r.getFood();
    long available = r.getSalary() - (fixed + variable + r.getSavings());
    int fixedRatio = ratioPercent(fixed, r.getSalary());
    TopExpense top = topExpenseOf(r);

    geminiInsightService
        .generate(
            new MoneyCalcGeminiInsightService.InsightInput(
                r.getSalary(),
                fixed,
                fixedRatio,
                top.label,
                top.amount,
                r.getRent(),
                r.getMaintenance(),
                r.getInsurance(),
                r.getCommunication(),
                r.getSubscription(),
                r.getTransport(),
                r.getFood(),
                r.getSavings(),
                available))
        .ifPresent(
            insight ->
                r.setAiInsight(
                    insight.fixedStatus(), insight.fixedStatusHeadline(), insight.comment()));
  }

  public List<MoneyCalcRecordSummaryResponse> getRecords(Long userId) {
    return recordRepository.findByUserIdOrderByYearMonthDesc(userId).stream()
        .map(this::toSummary)
        .toList();
  }

  public MoneyCalcReportResponse getRecord(Long userId, String yearMonth) {
    MoneyCalcRecord record =
        recordRepository
            .findByUserIdAndYearMonth(userId, yearMonth)
            .orElseThrow(() -> new CustomException(ErrorCode.MONEY_CALC_RECORD_NOT_FOUND));
    return buildReport(record);
  }

  @Transactional
  public void delete(Long userId, String yearMonth) {
    MoneyCalcRecord record =
        recordRepository
            .findByUserIdAndYearMonth(userId, yearMonth)
            .orElseThrow(() -> new CustomException(ErrorCode.MONEY_CALC_RECORD_NOT_FOUND));
    recordRepository.delete(record);
  }

  public List<MoneyCalcLoadCandidateResponse> getLoadCandidates(Long userId, String type) {
    boolean wantRent = "rent".equalsIgnoreCase(type);
    boolean wantMaintenance = "maintenance".equalsIgnoreCase(type);
    if (!wantRent && !wantMaintenance) {
      throw new CustomException(ErrorCode.INVALID_LOAD_CANDIDATE_TYPE);
    }

    List<Contract> activeContracts =
        contractRepository.findByUserIdAndStatusInAndDeletedFalse(userId, LOAD_CANDIDATE_STATUSES);

    List<MoneyCalcLoadCandidateResponse> out = new ArrayList<>();
    for (Contract c : activeContracts) {
      BigDecimal amount = wantRent ? c.getRentAmount() : c.getManagementFee();
      if (amount == null || amount.signum() <= 0) continue;

      // 라벨은 별칭 우선(입력했으면 별칭 노출, 없으면 원래 주소). 별칭(home/store/etc)은 프론트에서
      // 한글(집/가게/기타)로 변환. 아이콘용 type 은 실제 집/가게 구분인 propertyType 우선
      // (별칭 없어도 일반 집/가게 아이콘이 맞게), 없으면 별칭, 그래도 없으면 home.
      String label =
          (c.getPropertyAddressAlias() != null && !c.getPropertyAddressAlias().isBlank())
              ? c.getPropertyAddressAlias()
              : c.getPropertyAddress();
      String resolvedType =
          (c.getPropertyType() != null && !c.getPropertyType().isBlank())
              ? c.getPropertyType()
              : (c.getPropertyAddressAlias() != null && !c.getPropertyAddressAlias().isBlank())
                  ? c.getPropertyAddressAlias()
                  : "home";

      out.add(
          MoneyCalcLoadCandidateResponse.builder()
              .contractId(c.getId())
              .type(resolvedType)
              .label(label)
              .amount(amount.longValueExact())
              .build());
    }
    return out;
  }

  /**
   * 적금 상품 추천 목록.
   *
   * @param term 만기(개월). null/0이면 전 기간
   * @param sort "maxRate" 또는 "baseRate" (기본 baseRate)
   * @param limit 최대 개수 (기본 20)
   */
  public List<SavingsProductResponse> getSavings(Integer term, String sort, Integer limit) {
    List<FssSavingProductsClient.Entry> entries = fssSavingProductsClient.getEntries();
    int t = (term == null || term <= 0) ? 0 : term;
    int n = (limit == null || limit <= 0) ? 20 : Math.min(limit, 100);
    String sortKey = "maxRate".equalsIgnoreCase(sort) ? "maxRate" : "baseRate";

    return entries.stream()
        .filter(e -> t == 0 || e.saveTrm() == t)
        .sorted(
            (a, b) ->
                Double.compare(
                    "maxRate".equals(sortKey) ? b.intrRate2() : b.intrRate(),
                    "maxRate".equals(sortKey) ? a.intrRate2() : a.intrRate()))
        .limit(n)
        .map(this::toSavingsResponse)
        .toList();
  }

  private SavingsProductResponse toSavingsResponse(FssSavingProductsClient.Entry e) {
    List<String> tags = new ArrayList<>();
    if (e.saveTrm() > 0) tags.add(e.saveTrm() + "개월");
    if (e.rsrvTypeNm() != null && !e.rsrvTypeNm().isBlank()) tags.add(e.rsrvTypeNm());
    if (e.intrRateTypeNm() != null && !e.intrRateTypeNm().isBlank()) tags.add(e.intrRateTypeNm());
    if (e.spclCnd() != null && !e.spclCnd().isBlank() && !"-".equals(e.spclCnd().trim())) {
      tags.add("우대조건 있음");
    }
    return SavingsProductResponse.builder()
        .id(e.finPrdtCd() + "-" + e.saveTrm())
        .bank(e.korCoNm())
        .name(e.finPrdtNm())
        .baseRate(e.intrRate())
        .maxRate(e.intrRate2())
        .term(e.saveTrm())
        .tags(tags)
        .build();
  }

  // --- 매핑/계산 ---

  private MoneyCalcRecordSummaryResponse toSummary(MoneyCalcRecord r) {
    long fixed = fixedAmount(r);
    int ratio = ratioPercent(fixed, r.getSalary());
    long available = r.getSalary() - (fixed + r.getTransport() + r.getFood() + r.getSavings());
    return MoneyCalcRecordSummaryResponse.builder()
        .id(r.getId())
        .yearMonth(r.getYearMonth())
        .recordedAt(r.getRecordedAt())
        .income(r.getSalary())
        .fixedAmount(fixed)
        .fixedRatio(ratio)
        .available(available)
        .build();
  }

  private MoneyCalcReportResponse buildReport(MoneyCalcRecord r) {
    long fixed = fixedAmount(r);
    long variable = r.getTransport() + r.getFood();
    long available = r.getSalary() - (fixed + variable + r.getSavings());
    int fixedRatio = ratioPercent(fixed, r.getSalary());
    String ruleStatus = statusOf(fixedRatio);
    // Gemini 캐시가 있으면 그것을 우선, 없으면 rule-based.
    String fixedStatus =
        (r.getAiFixedStatus() != null && !r.getAiFixedStatus().isBlank())
            ? r.getAiFixedStatus()
            : ruleStatus;
    String fixedStatusHeadline =
        (r.getAiFixedStatusHeadline() != null && !r.getAiFixedStatusHeadline().isBlank())
            ? r.getAiFixedStatusHeadline()
            : fallbackHeadline(fixedStatus);

    TopExpense top = topExpenseOf(r);
    // "1년 뒤 모이는 돈 — 이대로 매달 모으면?": 적금 항목 + 남는 돈을 모두 모은다고 가정한 1년 누적액
    long monthlySaveable = r.getSavings() + Math.max(0L, available);
    long yearlySavings = monthlySaveable * 12L;
    long dailyBudget = Math.max(0L, available) / 30L;

    List<BreakdownItem> breakdown = buildBreakdown(r);
    String monthLabel = monthLabelOf(r.getYearMonth());
    String comment =
        (r.getAiComment() != null && !r.getAiComment().isBlank())
            ? r.getAiComment()
            : buildComment(fixedRatio, ruleStatus, top.label, available);

    return MoneyCalcReportResponse.builder()
        .id(r.getId())
        .yearMonth(r.getYearMonth())
        .recordedAt(r.getRecordedAt())
        .monthLabel(monthLabel)
        .salary(r.getSalary())
        .rent(r.getRent())
        .maintenance(r.getMaintenance())
        .transport(r.getTransport())
        .food(r.getFood())
        .insurance(r.getInsurance())
        .communication(r.getCommunication())
        .subscription(r.getSubscription())
        .savings(r.getSavings())
        .fixedAmount(fixed)
        .fixedRatio(fixedRatio)
        .fixedStatus(fixedStatus)
        .fixedStatusHeadline(fixedStatusHeadline)
        .remaining(available)
        .topExpenseAmount(top.amount)
        .topExpenseCategory(top.label)
        .yearlySavings(yearlySavings)
        .dailyBudget(dailyBudget)
        .breakdown(breakdown)
        .comment(comment)
        .build();
  }

  private static long fixedAmount(MoneyCalcRecord r) {
    return r.getRent()
        + r.getMaintenance()
        + r.getInsurance()
        + r.getCommunication()
        + r.getSubscription();
  }

  private static int ratioPercent(long part, long whole) {
    if (whole <= 0) return 0;
    return (int) Math.round(part * 100.0 / whole);
  }

  private static String statusOf(int ratio) {
    if (ratio <= 30) return "안정적";
    if (ratio <= 50) return "보통";
    return "주의";
  }

  /** Gemini 실패 시 라벨별 자연스러운 한 줄 폴백 ("주의 자금 흐름이에요" 같은 어색한 합성 방지). */
  private static String fallbackHeadline(String status) {
    return switch (status) {
      case "안정적" -> "안정적 자금 흐름이에요";
      case "보통" -> "일반적인 자금 흐름이에요";
      case "주의" -> "이번 달은 조금 빠듯해요";
      default -> "이번 달 자금 흐름이에요";
    };
  }

  private record TopExpense(String label, long amount) {}

  private static TopExpense topExpenseOf(MoneyCalcRecord r) {
    record E(String label, long amount) {}
    List<E> items =
        List.of(
            new E("월세", r.getRent()),
            new E("관리비", r.getMaintenance()),
            new E("교통비", r.getTransport()),
            new E("식비", r.getFood()),
            new E("보험", r.getInsurance()),
            new E("통신비", r.getCommunication()),
            new E("구독료", r.getSubscription()),
            new E("적금/청약", r.getSavings()));

    E top = items.get(0);
    for (E e : items) if (e.amount() > top.amount()) top = e;
    return new TopExpense(top.label(), top.amount());
  }

  private static List<BreakdownItem> buildBreakdown(MoneyCalcRecord r) {
    record E(String key, String label, long amount) {}
    List<E> items =
        List.of(
            new E("rent", "월세", r.getRent()),
            new E("maintenance", "관리비", r.getMaintenance()),
            new E("insurance", "보험", r.getInsurance()),
            new E("communication", "통신비", r.getCommunication()),
            new E("subscription", "구독료", r.getSubscription()),
            new E("transport", "교통비", r.getTransport()),
            new E("food", "식비", r.getFood()),
            new E("savings", "적금/청약", r.getSavings()));

    List<BreakdownItem> out = new ArrayList<>();
    for (E e : items) {
      if (e.amount() <= 0) continue;
      int percent = ratioPercent(e.amount(), r.getSalary());
      String tone = e.key().equals("rent") || e.key().equals("maintenance") ? "primary" : "default";
      out.add(
          BreakdownItem.builder()
              .key(e.key())
              .label(e.label())
              .amount(e.amount())
              .percent(percent)
              .tone(tone)
              .build());
    }
    return out;
  }

  private static String monthLabelOf(String yearMonth) {
    // "2026-03" → "3월"
    if (yearMonth == null) return "";
    int dash = yearMonth.indexOf('-');
    if (dash < 0 || dash + 1 >= yearMonth.length()) return yearMonth;
    String mm = yearMonth.substring(dash + 1);
    try {
      return Integer.parseInt(mm) + "월";
    } catch (NumberFormatException e) {
      return yearMonth;
    }
  }

  private static String buildComment(
      int fixedRatio, String status, String topLabel, long available) {
    if ("안정적".equals(status)) {
      return String.format("고정지출이 %d%%로 안정적이에요. 가장 큰 지출은 %s예요.", fixedRatio, topLabel);
    }
    if ("보통".equals(status)) {
      return String.format("고정지출이 %d%%로 보통 수준이에요. %s 지출이 가장 커요.", fixedRatio, topLabel);
    }
    return String.format("고정지출이 %d%%로 부담이 큰 편이에요. %s부터 점검해보세요.", fixedRatio, topLabel);
  }
}
