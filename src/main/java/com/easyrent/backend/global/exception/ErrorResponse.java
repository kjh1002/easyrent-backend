package com.easyrent.backend.global.exception;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ErrorResponse {

  private final String error;
  private final String message;

  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss.SSSXXX", timezone = "Asia/Seoul")
  private final Instant timestamp;

  private final Integer retryAfter;
  private final Object blockReasons;
  private final Object expected;
  private final Object actual;
  private final Object expiredAt;
  private final Object minOrderAmount;
  private final Object currentAmount;
  private final Object usedAt;
  private final Object deletedAt;
  private final Object activeContractsCount;
  private final Object alreadyIssuedUsers;
  private final Object currentBalance;
  private final Object requestedAmount;
}
