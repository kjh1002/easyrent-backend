package com.zette.backend.domain.v1.contract.dto.response;

import com.zette.backend.domain.v1.contract.entity.ContractDraft;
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

  public static ContractDraftResponse from(ContractDraft draft) {
    return ContractDraftResponse.builder()
        .id(draft.getId())
        .currentStep(draft.getCurrentStep())
        .firstData(draft.getFirstData())
        .secondData(draft.getSecondData())
        .thirdData(draft.getThirdData())
        .fourthData(draft.getFourthData())
        .fifthData(draft.getFifthData())
        .build();
  }
}
