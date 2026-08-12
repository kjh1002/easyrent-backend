package com.easyrent.backend.domain.v1.gasbill.service;

import java.time.YearMonth;
import org.springframework.stereotype.Component;

/**
 * 다음 달 가스비 예측 로직 (계절성 가중치 기반).
 *
 * <p>알고리즘
 *
 * <ol>
 *   <li>한국 가정용 도시가스 사용 패턴 기반 월별 계수표 (SEASONAL_FACTORS)
 *   <li>입력받은 3개월 청구액과 그 월들의 계수 합으로 "이 사용자의 평소 사용 강도" 계산
 *       <pre>intensity = (a1 + a2 + a3) / (f[m1] + f[m2] + f[m3])</pre>
 *   <li>다음 달 계수 × 사용자 강도 = 예측값
 * </ol>
 *
 * <p>단순 평균/회귀로는 못 잡는 "겨울 진입 시 급증" 패턴을 자연스럽게 반영. 외부 의존성 없이 결정적이고 비용 0. 정확도가 "딱 맞는" 수준은 아니지만 "대충 이럴
 * 것이다" 정도의 가이드로는 충분.
 *
 * <p>월별 계수 (연 평균 1.0 기준) — 한국가스공사 / 도시가스협회 자료 + 일반 가구 사례 종합
 *
 * <pre>
 *   1월 2.4 (최고) │  7월 0.22
 *   2월 2.1        │  8월 0.22 (최저)
 *   3월 1.4        │  9월 0.30
 *   4월 0.6        │ 10월 0.50
 *   5월 0.3        │ 11월 1.00 (난방 시작)
 *   6월 0.25       │ 12월 1.70
 * </pre>
 *
 * 겨울 최고(1월 2.4) vs 여름 최저(7~8월 0.22) ≈ 약 11배, 일반적인 청구 차이 5~7배와 부합.
 */
@Component
public class GasBillPredictor {

  /** index 0 = 1월, index 11 = 12월 */
  private static final double[] SEASONAL_FACTORS = {
    2.40, // 1월
    2.10, // 2월
    1.40, // 3월
    0.60, // 4월
    0.30, // 5월
    0.25, // 6월
    0.22, // 7월
    0.22, // 8월
    0.30, // 9월
    0.50, // 10월
    1.00, // 11월
    1.70 // 12월
  };

  public record Input(
      String month1, long amount1, String month2, long amount2, String month3, long amount3) {}

  public record Result(long predictedAmount) {}

  public Result predict(Input input) {
    int m1 = monthIndex(input.month1());
    int m2 = monthIndex(input.month2());
    int m3 = monthIndex(input.month3());

    double inputSum = (double) input.amount1() + input.amount2() + input.amount3();
    double factorSum = SEASONAL_FACTORS[m1] + SEASONAL_FACTORS[m2] + SEASONAL_FACTORS[m3];

    // 입력값이 모두 0이거나 비정상이면 안전하게 단순 평균
    if (factorSum <= 0) return new Result(Math.round(inputSum / 3.0));

    double intensity = inputSum / factorSum;
    int nextMonth = (m3 + 1) % 12;
    long predicted = Math.round(intensity * SEASONAL_FACTORS[nextMonth]);
    return new Result(Math.max(0, predicted));
  }

  /** "2026-03" → 2 (0-indexed). 파싱 실패 시 0(1월). */
  private static int monthIndex(String yyyymm) {
    try {
      return YearMonth.parse(yyyymm).getMonthValue() - 1;
    } catch (Exception e) {
      return 0;
    }
  }
}
