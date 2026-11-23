package com.easyrent.backend.domain.v1.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/** 이지렌트 수수료·혜택 정책(2026-10-04) 문서의 검증 케이스를 그대로 고정한다. */
@Tag("unit")
class FeePolicyTest {

  private static final BigDecimal PRE = new BigDecimal("0.01");

  // 문서 4장 검증 케이스 + 1.1 계산 예시: 기준금액, 쿠폰%p, 선정산, 사용포인트 → 수수료합계(부가세 포함), 총결제액, 적립
  // [포인트 종료 2026-10] 적립률 0 — 적립 컬럼은 전부 0 (종료 전 기대값: 319/429/0/110/309/160/215)
  @ParameterizedTest
  @CsvSource({
    "1000000, 0,   false, 0,    31900, 1031900, 0",
    "1000000, 0,   true,  0,    42900, 1042900, 0",
    "1000000, 2.9, false, 0,    0,     1000000, 0",
    "1000000, 2.9, true,  0,    11000, 1011000, 0",
    "1000000, 0,   false, 1000, 31900, 1030900, 0",
    "500000,  0,   false, 0,    15950, 515950,  0",
    "500000,  0,   true,  0,    21450, 521450,  0",
  })
  void policyCases(
      long amount,
      String couponPp,
      boolean pre,
      int usePoint,
      long feeWithVat,
      long total,
      int earn) {
    BigDecimal base = BigDecimal.valueOf(amount);
    BigDecimal baseRate =
        PaymentService.FEE_RATE.subtract(new BigDecimal(couponPp).movePointLeft(2));
    var fees = PaymentService.FeeBreakdown.of(base, baseRate, pre ? PRE : BigDecimal.ZERO);

    assertThat(fees.feeWithVat()).isEqualByComparingTo(BigDecimal.valueOf(feeWithVat));
    BigDecimal finalAmount = base.add(fees.feeWithVat()).subtract(BigDecimal.valueOf(usePoint));
    assertThat(finalAmount).isEqualByComparingTo(BigDecimal.valueOf(total));

    Payment payment = mock(Payment.class);
    when(payment.getBaseAmount()).thenReturn(base);
    when(payment.getFinalAmount()).thenReturn(finalAmount);
    assertThat(PaymentService.earnedPointsOf(payment)).isEqualTo(earn);
  }

  @Test
  void feeAndVatAreRoundedHalfUp() {
    // 수수료 655,500 × 1.4% = 9,177 / 부가세 917.7 → 918 (반올림)
    var fees =
        PaymentService.FeeBreakdown.of(
            new BigDecimal("655500"), new BigDecimal("0.014"), BigDecimal.ZERO);
    assertThat(fees.fee()).isEqualByComparingTo("9177");
    assertThat(fees.vat()).isEqualByComparingTo("918");
  }

  @Test
  void fractionalFeeIsRoundedHalfUp() {
    // 100,500 × 2.9% = 2,914.5 → 2,915 / 부가세 291.5 → 292
    var fees =
        PaymentService.FeeBreakdown.of(
            new BigDecimal("100500"), PaymentService.FEE_RATE, BigDecimal.ZERO);
    assertThat(fees.fee()).isEqualByComparingTo("2915");
    assertThat(fees.vat()).isEqualByComparingTo("292");
  }

  @Test
  void vatIsDerivedFromStoredAmounts() {
    // 100만원 일반정산, 1,000P 사용: 1,000,000 + 29,000 + 0 + 2,900 − 1,000 = 1,030,900
    Payment payment = mock(Payment.class);
    when(payment.getBaseAmount()).thenReturn(new BigDecimal("1000000"));
    when(payment.getFee()).thenReturn(new BigDecimal("29000"));
    when(payment.getPreSettlementFee()).thenReturn(BigDecimal.ZERO);
    when(payment.getPointDiscount()).thenReturn(new BigDecimal("1000"));
    when(payment.getFinalAmount()).thenReturn(new BigDecimal("1030900"));
    assertThat(PaymentService.vatOf(payment)).isEqualByComparingTo("2900");
  }

  @Test
  void cancelRules() {
    Contract contract = mock(Contract.class);
    when(contract.getNextPaymentDate()).thenReturn(LocalDate.of(2026, 10, 10));
    Payment normal = mock(Payment.class);
    when(normal.getContract()).thenReturn(contract);
    Payment preSettled = mock(Payment.class);
    when(preSettled.isPreSettlement()).thenReturn(true);

    assertThat(PaymentService.isUserCancelable(normal, LocalDateTime.of(2026, 10, 9, 22, 59)))
        .isTrue();
    assertThat(PaymentService.isUserCancelable(normal, LocalDateTime.of(2026, 10, 9, 23, 0)))
        .isFalse();
    assertThat(PaymentService.isUserCancelable(preSettled, LocalDateTime.of(2026, 10, 1, 9, 0)))
        .isFalse();

    // 송금 실패 건은 마감이 지났어도, 선정산이어도 사용자가 직접 취소할 수 있다.
    Payment failed = mock(Payment.class);
    when(failed.getTransferFailedAt()).thenReturn(LocalDateTime.of(2026, 10, 10, 10, 0));
    when(failed.isPreSettlement()).thenReturn(true);
    assertThat(PaymentService.isUserCancelable(failed, LocalDateTime.of(2026, 10, 11, 9, 0)))
        .isTrue();
    assertThat(PaymentService.isTransferFailed(failed)).isTrue();
    // 취소를 마치면 '송금 실패'가 아니라 '결제 취소'로 보인다.
    when(failed.getCancelledAt()).thenReturn(LocalDateTime.of(2026, 10, 11, 9, 1));
    assertThat(PaymentService.isTransferFailed(failed)).isFalse();
  }
}
