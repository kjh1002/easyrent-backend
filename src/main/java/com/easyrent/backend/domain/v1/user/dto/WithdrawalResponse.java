package com.easyrent.backend.domain.v1.user.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class WithdrawalResponse {

  private String message;

  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime deletedAt;

  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime recoverableUntil;

  @Builder
  public WithdrawalResponse(
      String message, LocalDateTime deletedAt, LocalDateTime recoverableUntil) {
    this.message = message;
    this.deletedAt = deletedAt;
    this.recoverableUntil = recoverableUntil;
  }
}
