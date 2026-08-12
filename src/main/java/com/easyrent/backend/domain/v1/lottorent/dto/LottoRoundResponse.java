package com.easyrent.backend.domain.v1.lottorent.dto;

import java.time.LocalDateTime;
import java.util.List;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class LottoRoundResponse {

  private Long id;
  private LocalDateTime generatedAt;
  private List<LottoLineResponse> lines;

  @Builder
  public LottoRoundResponse(Long id, LocalDateTime generatedAt, List<LottoLineResponse> lines) {
    this.id = id;
    this.generatedAt = generatedAt;
    this.lines = lines;
  }
}
