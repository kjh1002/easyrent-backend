package com.easyrent.backend.domain.v1.lottorent.service;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;

/** 로또 번호 랜덤 생성기. 1~45 중 6개 + 보너스 1개를 생성. */
@Component
public class LottoNumberGenerator {

  private static final int MIN = 1;
  private static final int MAX = 45;
  private static final int PICK = 6;

  public record GeneratedLine(String numbersCsv, int bonus) {}

  /** 정렬된 콤마 문자열 형태의 6개 번호와, 그와 겹치지 않는 보너스를 반환. */
  public GeneratedLine generate() {
    List<Integer> pool = new ArrayList<>(MAX);
    for (int i = MIN; i <= MAX; i++) pool.add(i);

    ThreadLocalRandom random = ThreadLocalRandom.current();
    // Fisher-Yates: 앞 7개만 셔플
    int needed = PICK + 1;
    for (int i = 0; i < needed; i++) {
      int j = i + random.nextInt(pool.size() - i);
      java.util.Collections.swap(pool, i, j);
    }

    List<Integer> picks = new ArrayList<>(pool.subList(0, PICK));
    java.util.Collections.sort(picks);
    int bonus = pool.get(PICK);

    String numbersCsv = picks.stream().map(String::valueOf).collect(Collectors.joining(","));
    return new GeneratedLine(numbersCsv, bonus);
  }
}
