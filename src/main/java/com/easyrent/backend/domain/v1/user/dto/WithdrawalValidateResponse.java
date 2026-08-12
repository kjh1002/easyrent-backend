package com.easyrent.backend.domain.v1.user.dto;

import java.util.List;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class WithdrawalValidateResponse {

  private Boolean canWithdraw;
  private List<String> blockReasons;
  private List<String> warnings;

  @Builder
  public WithdrawalValidateResponse(
      Boolean canWithdraw, List<String> blockReasons, List<String> warnings) {
    this.canWithdraw = canWithdraw;
    this.blockReasons = blockReasons != null ? blockReasons : List.of();
    this.warnings = warnings != null ? warnings : List.of();
  }
}
