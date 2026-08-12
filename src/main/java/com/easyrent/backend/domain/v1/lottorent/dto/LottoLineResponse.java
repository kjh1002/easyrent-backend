package com.easyrent.backend.domain.v1.lottorent.dto;

import java.util.List;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class LottoLineResponse {

  private Long id;
  private int lineIndex;
  private List<Integer> numbers;
  private int bonus;
  private boolean liked;

  @Builder
  public LottoLineResponse(
      Long id, int lineIndex, List<Integer> numbers, int bonus, boolean liked) {
    this.id = id;
    this.lineIndex = lineIndex;
    this.numbers = numbers;
    this.bonus = bonus;
    this.liked = liked;
  }
}
