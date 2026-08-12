package com.easyrent.backend.domain.v1.moneycalc.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class MoneyCalcSaveRequest {

  /** "YYYY-MM" 형식. 같은 월의 재계산은 upsert. */
  @NotBlank
  @Pattern(regexp = "^\\d{4}-(0[1-9]|1[0-2])$", message = "yearMonth는 YYYY-MM 형식이어야 합니다.")
  private String yearMonth;

  @PositiveOrZero private long salary;
  @PositiveOrZero private long rent;
  @PositiveOrZero private long maintenance;
  @PositiveOrZero private long transport;
  @PositiveOrZero private long food;
  @PositiveOrZero private long insurance;
  @PositiveOrZero private long communication;
  @PositiveOrZero private long subscription;
  @PositiveOrZero private long savings;
}
