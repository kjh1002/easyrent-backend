package com.easyrent.backend.domain.v1.gasbill.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 직전 3개월 가스비 청구액. 서버가 다음 달 예측값을 계산해 함께 저장. */
@Getter
@Setter
@NoArgsConstructor
public class GasBillSaveRequest {

  /** 가장 오래된 입력 달 "YYYY-MM" */
  @NotBlank
  @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$")
  private String month1;

  @PositiveOrZero private long amount1;

  @NotBlank
  @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$")
  private String month2;

  @PositiveOrZero private long amount2;

  /** 가장 최근 입력 달 */
  @NotBlank
  @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$")
  private String month3;

  @PositiveOrZero private long amount3;
}
