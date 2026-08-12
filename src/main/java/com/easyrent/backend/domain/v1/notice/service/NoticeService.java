package com.easyrent.backend.domain.v1.notice.service;

import com.easyrent.backend.domain.v1.notice.dto.NoticeResponses.NoticeDetail;
import com.easyrent.backend.domain.v1.notice.dto.NoticeResponses.NoticeNavItem;
import com.easyrent.backend.domain.v1.notice.dto.NoticeResponses.NoticeSummary;
import com.easyrent.backend.domain.v1.notice.entity.Notice;
import com.easyrent.backend.domain.v1.notice.repository.NoticeRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class NoticeService {

  private static final int MAX_LIST_SIZE = 500;

  /** 공지 등록일(published_at) 기준 이 일수 이내면 isNew=true (파란 점) */
  private static final int NEW_DAYS = 7;

  private static final Sort DEFAULT_SORT =
      Sort.by(Sort.Direction.DESC, "publishedAt").and(Sort.by(Sort.Direction.DESC, "id"));
  private static final DateTimeFormatter DATE_DISPLAY = DateTimeFormatter.ofPattern("yyyy.MM.dd");

  private final NoticeRepository noticeRepository;

  /** published_at이 오늘 기준 7일 이내면 true */
  private static boolean isNewByPublishedAt(LocalDate publishedAt) {
    if (publishedAt == null) return false;
    LocalDate today = LocalDate.now();
    return !publishedAt.isAfter(today) && !publishedAt.isBefore(today.minusDays(NEW_DAYS));
  }

  /**
   * 공지 목록 - 카테고리/검색 필터, 최신순
   *
   * @param category null/빈문자=전체, EVENT=이벤트, OPERATION=운영
   * @param keyword 제목·본문 검색 (null/빈문자면 무시)
   */
  public List<NoticeSummary> getNotices(String category, String keyword) {
    String cat = emptyToNull(category);
    String kw = emptyToNull(keyword);
    List<Notice> list =
        noticeRepository.findActiveNotices(cat, kw, PageRequest.of(0, MAX_LIST_SIZE, DEFAULT_SORT));
    return list.stream()
        .map(
            n ->
                NoticeSummary.builder()
                    .id(n.getId())
                    .title(n.getTitle())
                    .dateDisplay(n.getPublishedAt().format(DATE_DISPLAY))
                    .isNew(isNewByPublishedAt(n.getPublishedAt()))
                    .build())
        .toList();
  }

  /** 공지 상세 + 이전글/다음글 ID (동일 필터·정렬 기준) */
  public NoticeDetail getNoticeDetail(Long id, String category, String keyword) {
    Notice notice =
        noticeRepository
            .findById(id)
            .orElseThrow(() -> new CustomException(ErrorCode.RESOURCE_NOT_FOUND));
    if (!Boolean.TRUE.equals(notice.getActive())) {
      throw new CustomException(ErrorCode.RESOURCE_NOT_FOUND);
    }
    String cat = emptyToNull(category);
    String kw = emptyToNull(keyword);
    List<Notice> ordered =
        noticeRepository.findActiveNotices(cat, kw, PageRequest.of(0, MAX_LIST_SIZE, DEFAULT_SORT));
    int idx = -1;
    for (int i = 0; i < ordered.size(); i++) {
      if (ordered.get(i).getId().equals(id)) {
        idx = i;
        break;
      }
    }
    Notice prev = idx > 0 ? ordered.get(idx - 1) : null;
    Notice next = idx >= 0 && idx < ordered.size() - 1 ? ordered.get(idx + 1) : null;
    return NoticeDetail.builder()
        .id(notice.getId())
        .categoryCode(notice.getCategoryCode())
        .categoryName(notice.getCategoryName())
        .title(notice.getTitle())
        .content(notice.getContent())
        .dateDisplay(notice.getPublishedAt().format(DATE_DISPLAY))
        .isNew(isNewByPublishedAt(notice.getPublishedAt()))
        .previousNotice(
            prev != null
                ? NoticeNavItem.builder().id(prev.getId()).title(prev.getTitle()).build()
                : null)
        .nextNotice(
            next != null
                ? NoticeNavItem.builder().id(next.getId()).title(next.getTitle()).build()
                : null)
        .build();
  }

  private static String emptyToNull(String s) {
    return s == null || s.isBlank() ? null : s.trim();
  }
}
