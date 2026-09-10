package com.easyrent.backend.domain.v1.payment.dto.bigs;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 빅스페이먼츠 공통 응답 envelope 의 result 블록. 성공 시 code=200, message=success. */
@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class BigsResult {

  private Integer code;
  private String message;

  public boolean isSuccess() {
    return code != null && code == 200;
  }
}
