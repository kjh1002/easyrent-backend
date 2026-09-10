package com.easyrent.backend.domain.v1.payment.dto.bigs;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 빅스페이먼츠 이체 확인증 조회 응답. url 은 미발급 상태면 빈 문자열일 수 있다. */
@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class BigsCertificateResponse {

  private BigsResult result;
  private Payload payload;

  public boolean isSuccess() {
    return result != null && result.isSuccess();
  }

  /** 발급된 확인증 URL. 없으면 null. */
  public String certificateUrl() {
    if (payload == null || payload.getUrl() == null || payload.getUrl().isBlank()) {
      return null;
    }
    return payload.getUrl();
  }

  @Getter
  @Setter
  @NoArgsConstructor
  @JsonIgnoreProperties(ignoreUnknown = true)
  public static class Payload {
    private String url;
  }
}
