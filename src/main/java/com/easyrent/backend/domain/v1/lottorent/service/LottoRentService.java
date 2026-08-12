package com.easyrent.backend.domain.v1.lottorent.service;

import com.easyrent.backend.domain.v1.lottorent.dto.LineLikeBatchRequest;
import com.easyrent.backend.domain.v1.lottorent.dto.LottoDateSummaryResponse;
import com.easyrent.backend.domain.v1.lottorent.dto.LottoLineResponse;
import com.easyrent.backend.domain.v1.lottorent.dto.LottoRoundResponse;
import com.easyrent.backend.domain.v1.lottorent.entity.LottoLine;
import com.easyrent.backend.domain.v1.lottorent.entity.LottoRound;
import com.easyrent.backend.domain.v1.lottorent.repository.LottoLineRepository;
import com.easyrent.backend.domain.v1.lottorent.repository.LottoRoundRepository;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LottoRentService {

  private static final int LINES_PER_ROUND = 5;

  private final LottoRoundRepository roundRepository;
  private final LottoLineRepository lineRepository;
  private final LottoNumberGenerator generator;
  private final UserRepository userRepository;

  @Transactional
  public LottoRoundResponse createRound(Long userId) {
    User user =
        userRepository
            .findByIdAndDeletedFalse(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    LottoRound round = LottoRound.builder().user(user).generatedAt(LocalDateTime.now()).build();
    for (int i = 0; i < LINES_PER_ROUND; i++) {
      LottoNumberGenerator.GeneratedLine g = generator.generate();
      round.addLine(
          LottoLine.builder()
              .lineIndex(i)
              .numbers(g.numbersCsv())
              .bonus(g.bonus())
              .liked(false)
              .build());
    }

    LottoRound saved = roundRepository.save(round);
    return toRoundResponse(saved, /* onlyLiked= */ false);
  }

  public List<LottoRoundResponse> getRoundsByDate(Long userId, LocalDate date) {
    if (date == null) throw new CustomException(ErrorCode.INVALID_LOTTO_DATE);
    LocalDateTime start = date.atStartOfDay();
    LocalDateTime end = date.plusDays(1).atStartOfDay();
    return roundRepository.findByUserAndDateRange(userId, start, end).stream()
        .map(r -> toRoundResponse(r, false))
        .toList();
  }

  public List<LottoRoundResponse> getSavedRounds(Long userId) {
    return roundRepository.findSavedByUser(userId).stream()
        .map(r -> toRoundResponse(r, /* onlyLiked= */ true))
        .toList();
  }

  public List<LottoDateSummaryResponse> getDateSummaries(Long userId) {
    return roundRepository.findDateSummariesByUser(userId).stream()
        .map(
            row -> {
              LocalDate date = toLocalDate(row[0]);
              long count = ((Number) row[1]).longValue();
              return LottoDateSummaryResponse.builder().date(date).count(count).build();
            })
        .toList();
  }

  private static LocalDate toLocalDate(Object value) {
    if (value instanceof LocalDate ld) return ld;
    if (value instanceof Date d) return d.toLocalDate();
    if (value instanceof LocalDateTime ldt) return ldt.toLocalDate();
    throw new IllegalStateException("Unexpected date type: " + value.getClass());
  }

  @Transactional
  public LottoLineResponse updateLineLike(Long userId, Long lineId, boolean liked) {
    LottoLine line =
        lineRepository.findAllByIdsForUser(List.of(lineId), userId).stream()
            .findFirst()
            .orElseThrow(() -> new CustomException(ErrorCode.LOTTO_LINE_NOT_FOUND));
    line.setLiked(liked);
    return toLineResponse(line);
  }

  @Transactional
  public void updateLinesLikeBatch(Long userId, LineLikeBatchRequest request) {
    List<Long> ids =
        request.getUpdates().stream().map(LineLikeBatchRequest.Item::getLineId).toList();
    List<LottoLine> lines = lineRepository.findAllByIdsForUser(ids, userId);
    Map<Long, LottoLine> byId = new HashMap<>();
    for (LottoLine l : lines) byId.put(l.getId(), l);

    // 요청한 lineId 중 사용자 소유가 아닌 게 하나라도 있으면 거부 (부분 성공 방지)
    if (byId.size() != ids.size()) {
      throw new CustomException(ErrorCode.LOTTO_LINE_NOT_FOUND);
    }
    for (LineLikeBatchRequest.Item item : request.getUpdates()) {
      byId.get(item.getLineId()).setLiked(item.getLiked());
    }
  }

  // --- 매핑 ---

  private LottoRoundResponse toRoundResponse(LottoRound round, boolean onlyLiked) {
    List<LottoLineResponse> lineResponses =
        round.getLines().stream()
            .filter(l -> !onlyLiked || l.isLiked())
            .sorted((a, b) -> Integer.compare(a.getLineIndex(), b.getLineIndex()))
            .map(this::toLineResponse)
            .toList();

    return LottoRoundResponse.builder()
        .id(round.getId())
        .generatedAt(round.getGeneratedAt())
        .lines(lineResponses)
        .build();
  }

  private LottoLineResponse toLineResponse(LottoLine line) {
    List<Integer> numbers =
        Arrays.stream(line.getNumbers().split(",")).map(Integer::parseInt).toList();
    return LottoLineResponse.builder()
        .id(line.getId())
        .lineIndex(line.getLineIndex())
        .numbers(numbers)
        .bonus(line.getBonus())
        .liked(line.isLiked())
        .build();
  }
}
