package com.easyrent.backend.domain.v1.payment.service;

import com.easyrent.backend.domain.v1.holiday.repository.HolidayRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 선정산 판정/수수료 산정. 결제일~송금일 사이에 정상 송금이 가능한 영업일이 없으면 선정산 대상이다.
 *
 * <p>판정: 반열린 구간 {@code (결제일, 송금일]}(송금일 포함, 결제일 제외)에 영업일이 하나도 없으면 선정산.
 *
 * <ul>
 *   <li>송금일 == 결제일 → 당일(SAME_DAY)
 *   <li>송금일 &gt; 결제일 이고 구간에 영업일 없음 → 휴일(HOLIDAY)
 *   <li>그 외 → 일반 결제(미적용)
 * </ul>
 */
@Service
@RequiredArgsConstructor
public class PreSettlementService {

  /** 선정산 수수료율 (월세+관리비 기준). */
  private static final BigDecimal FEE_RATE = new BigDecimal("0.01");

  /** 표시용 수수료율(%) — 프론트 노출. */
  private static final BigDecimal FEE_RATE_PERCENT = new BigDecimal("1.0");

  /** 당일 송금 마감 시각 — 납부일 당일 23:30 이후엔 당일(SAME_DAY) 결제 불가. */
  private static final LocalTime SAME_DAY_CUTOFF = LocalTime.of(23, 30);

  private final HolidayRepository holidayRepository;

  public boolean isBusinessDay(LocalDate date) {
    DayOfWeek dow = date.getDayOfWeek();
    if (dow == DayOfWeek.SATURDAY || dow == DayOfWeek.SUNDAY) {
      return false;
    }
    return !holidayRepository.existsByDate(date);
  }

  /** 결제일(오늘)과 송금일로 선정산 여부/유형을 판정한다. */
  public PreSettlementInfo evaluate(LocalDate payDate, LocalDate transferDate) {
    if (payDate == null || transferDate == null || transferDate.isBefore(payDate)) {
      return PreSettlementInfo.none();
    }
    if (transferDate.isEqual(payDate)) {
      return PreSettlementInfo.applied(PreSettlementType.SAME_DAY);
    }
    // (결제일, 송금일] 구간에 영업일이 하나라도 있으면 일반 결제
    for (LocalDate d = payDate.plusDays(1); !d.isAfter(transferDate); d = d.plusDays(1)) {
      if (isBusinessDay(d)) {
        return PreSettlementInfo.none();
      }
    }
    return PreSettlementInfo.applied(PreSettlementType.HOLIDAY);
  }

  /** 선정산 수수료 = round((월세 + 관리비) × 1.0%) — 결제 준비와 같은 반올림. */
  public BigDecimal calculateFee(BigDecimal rentAmount, BigDecimal managementFee) {
    BigDecimal base =
        (rentAmount != null ? rentAmount : BigDecimal.ZERO)
            .add(managementFee != null ? managementFee : BigDecimal.ZERO);
    return base.multiply(FEE_RATE).setScale(0, RoundingMode.HALF_UP);
  }

  public BigDecimal feeRate() {
    return FEE_RATE;
  }

  public BigDecimal feeRatePercent() {
    return FEE_RATE_PERCENT;
  }

  /** 당일 송금 마감(납부일 당일 23:30) 경과 여부. */
  public boolean isSameDayCutoffPassed(LocalTime time) {
    return !time.isBefore(SAME_DAY_CUTOFF);
  }

  public enum PreSettlementType {
    SAME_DAY,
    HOLIDAY
  }

  /** 선정산 판정 결과. */
  public record PreSettlementInfo(boolean applicable, PreSettlementType type) {

    public static PreSettlementInfo none() {
      return new PreSettlementInfo(false, null);
    }

    public static PreSettlementInfo applied(PreSettlementType type) {
      return new PreSettlementInfo(true, type);
    }
  }
}
