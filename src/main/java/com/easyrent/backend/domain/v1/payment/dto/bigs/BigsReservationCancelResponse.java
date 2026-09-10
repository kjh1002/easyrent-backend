package com.easyrent.backend.domain.v1.payment.dto.bigs;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * 빅스페이먼츠 예약 이체 취소 응답. 취소 불가 상태가 하나라도 섞이면 전체가 409 로 실패한다(부분 취소 없음). 이미 CANCELED 인 항목은 멱등 처리되어 정상
 * 반환된다.
 */
@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class BigsReservationCancelResponse {

  private BigsResult result;
  private Payload payload;

  public boolean isSuccess() {
    return result != null && result.isSuccess();
  }

  @Getter
  @Setter
  @NoArgsConstructor
  @JsonIgnoreProperties(ignoreUnknown = true)
  public static class Payload {
    private String requestId;
    private Integer count;
    private List<Long> canceledItemIds;
  }
}
