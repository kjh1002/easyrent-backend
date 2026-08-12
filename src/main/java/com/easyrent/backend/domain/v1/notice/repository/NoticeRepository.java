package com.easyrent.backend.domain.v1.notice.repository;

import com.easyrent.backend.domain.v1.notice.entity.Notice;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface NoticeRepository extends JpaRepository<Notice, Long> {

  /** 활성 공지 전체 (관리자 목록용) */
  List<Notice> findAllByOrderByPublishedAtDescIdDesc();

  /**
   * 활성 공지 목록 - 카테고리/키워드 필터, publishedAt 내림차순
   *
   * @param category null/빈문자면 전체, 아니면 categoryCode 일치
   * @param keyword null/빈문자면 검색 없음, 아니면 title/content like
   */
  @Query(
      "SELECT n FROM Notice n WHERE n.active = true "
          + "AND (:category IS NULL OR :category = '' OR n.categoryCode = :category) "
          + "AND (:keyword IS NULL OR :keyword = '' OR LOWER(n.title) LIKE LOWER(CONCAT('%', :keyword, '%')) OR LOWER(n.content) LIKE LOWER(CONCAT('%', :keyword, '%')))")
  List<Notice> findActiveNotices(
      @Param("category") String category, @Param("keyword") String keyword, Pageable pageable);
}
