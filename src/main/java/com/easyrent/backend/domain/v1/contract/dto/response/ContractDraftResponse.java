package com.easyrent.backend.domain.v1.contract.dto.response;

import com.easyrent.backend.domain.v1.contract.entity.ContractDraft;
import java.time.Instant;
import java.time.ZoneId;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class ContractDraftResponse {

  private Long id;
  private Integer currentStep;
  private String firstData;
  private String secondData;
  private String thirdData;
  private String fourthData;
  private String fifthData;

  /** 홈 카드 정렬용. 마지막 step 저장 시각 (= 마지막 상태 갱신). */
  private Instant updatedAt;

  public static ContractDraftResponse from(ContractDraft draft) {
    return ContractDraftResponse.builder()
        .id(draft.getId())
        .currentStep(draft.getCurrentStep())
        .firstData(draft.getFirstData())
        .secondData(draft.getSecondData())
        .thirdData(draft.getThirdData())
        .fourthData(draft.getFourthData())
        .fifthData(draft.getFifthData())
        .updatedAt(
            draft.getUpdatedAt() != null
                ? draft.getUpdatedAt().atZone(ZoneId.of("Asia/Seoul")).toInstant()
                : null)
        .build();
  }
}
