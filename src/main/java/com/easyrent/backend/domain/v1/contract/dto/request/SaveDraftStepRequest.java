package com.easyrent.backend.domain.v1.contract.dto.request;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class SaveDraftStepRequest {

  private Integer step;
  private String stepData;
}
