package com.easyrent.backend.domain.v1.admin.service;

import com.easyrent.backend.domain.v1.notice.entity.Notice;
import com.easyrent.backend.domain.v1.notice.repository.NoticeRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class AdminNoticeService {

  private final NoticeRepository noticeRepository;

  public Notice create(
      String categoryCode,
      String categoryName,
      String title,
      String content,
      LocalDate publishedAt,
      Integer sortOrder,
      Boolean active,
      Boolean isNew) {
    Notice notice =
        Notice.builder()
            .categoryCode(categoryCode)
            .categoryName(categoryName)
            .title(title)
            .content(content)
            .publishedAt(publishedAt != null ? publishedAt : LocalDate.now())
            .sortOrder(sortOrder != null ? sortOrder : 0)
            .active(active != null ? active : true)
            .isNew(isNew != null ? isNew : false)
            .build();
    return noticeRepository.save(notice);
  }

  public Notice update(
      Long id,
      String categoryCode,
      String categoryName,
      String title,
      String content,
      LocalDate publishedAt,
      Integer sortOrder,
      Boolean active,
      Boolean isNew) {
    Notice notice =
        noticeRepository
            .findById(id)
            .orElseThrow(() -> new CustomException(ErrorCode.RESOURCE_NOT_FOUND));
    notice.update(
        categoryCode, categoryName, title, content, publishedAt, sortOrder, active, isNew);
    return notice;
  }

  @Transactional(readOnly = true)
  public List<Notice> getAll() {
    return noticeRepository.findAllByOrderByPublishedAtDescIdDesc();
  }
}
