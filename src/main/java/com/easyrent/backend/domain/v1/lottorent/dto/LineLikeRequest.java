package com.easyrent.backend.domain.v1.lottorent.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class LineLikeRequest {

  @NotNull private Boolean liked;
}
