package com.easyrent.backend.global.common;

import lombok.AllArgsConstructor;
import lombok.Getter;

/** 간단한 메시지 응답 DTO */
@Getter
@AllArgsConstructor
@lombok.Builder
public class MessageResponse {

  private final String message;
}
