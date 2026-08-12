package com.easyrent.backend.global.exception;

import lombok.Getter;

/** 비즈니스 예외 - ErrorCode와 추가 data(Map) 포함 */
@Getter
public class CustomException extends RuntimeException {

  private final ErrorCode errorCode;
  private final Object data;

  public CustomException(ErrorCode errorCode) {
    super(errorCode.getMessage());
    this.errorCode = errorCode;
    this.data = null;
  }

  public CustomException(ErrorCode errorCode, Object data) {
    super(errorCode.getMessage());
    this.errorCode = errorCode;
    this.data = data;
  }

  public CustomException(ErrorCode errorCode, String message) {
    super(message);
    this.errorCode = errorCode;
    this.data = null;
  }
}
