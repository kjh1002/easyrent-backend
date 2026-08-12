package com.easyrent.backend.domain.v1.lottorent.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class LineLikeBatchRequest {

  @NotEmpty @Valid private List<Item> updates;

  @Getter
  @Setter
  @NoArgsConstructor
  public static class Item {
    @NotNull private Long lineId;
    @NotNull private Boolean liked;
  }
}
