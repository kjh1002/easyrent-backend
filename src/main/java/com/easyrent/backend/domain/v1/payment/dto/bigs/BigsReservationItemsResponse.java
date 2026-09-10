package com.easyrent.backend.domain.v1.payment.dto.bigs;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 빅스페이먼츠 예약 이체 목록 조회 응답. items[].id 가 예약 취소 API 의 itemIds 로 쓰인다. */
@Getter
@Setter
@NoArgsConstructor
@JsonIgnoreProperties(ignoreUnknown = true)
public class BigsReservationItemsResponse {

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
    private List<Item> items;
  }

  @Getter
  @Setter
  @NoArgsConstructor
  @JsonIgnoreProperties(ignoreUnknown = true)
  public static class Item {

    /** RESERVE 상태만 취소 가능. CANCELED 는 재요청 가능. */
    public static final String STATUS_RESERVE = "RESERVE";

    private Long id;
    private BigDecimal amount;
    private String bankCode;
    private String accountNumber;
    private String accountHolder;
    private String merchantName;
    private String receiverContent;
    private String clientNote;
    private String reservedTransferAt;
    private String status;

    public boolean isCancelable() {
      return STATUS_RESERVE.equals(status);
    }
  }
}
