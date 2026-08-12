package com.easyrent.backend.domain.v1.notice.entity;

import com.easyrent.backend.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "notices")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Notice extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  /** 카테고리 코드 (예: EVENT, OPERATION - 전체/이벤트/운영 탭용) */
  @Column(nullable = false, length = 50)
  private String categoryCode;

  /** 카테고리 표시 이름 (예: 이벤트, 운영) */
  @Column(nullable = false, length = 50)
  private String categoryName;

  @Column(nullable = false, length = 200)
  private String title;

  @Column(nullable = false, columnDefinition = "TEXT")
  private String content;

  /** 노출용 공지 날짜 (목록/상세에 표시) */
  @Column(nullable = false, name = "published_at")
  private LocalDate publishedAt;

  @Column(nullable = false)
  private Integer sortOrder;

  @Column(nullable = false)
  private Boolean active;

  /** NEW 뱃지/파란점 표시 여부 */
  @Column(nullable = false, name = "is_new")
  private Boolean isNew;

  @Builder
  public Notice(
      String categoryCode,
      String categoryName,
      String title,
      String content,
      LocalDate publishedAt,
      Integer sortOrder,
      Boolean active,
      Boolean isNew) {
    this.categoryCode = categoryCode;
    this.categoryName = categoryName;
    this.title = title;
    this.content = content;
    this.publishedAt = publishedAt;
    this.sortOrder = sortOrder;
    this.active = active;
    this.isNew = isNew != null ? isNew : false;
  }

  public void update(
      String categoryCode,
      String categoryName,
      String title,
      String content,
      LocalDate publishedAt,
      Integer sortOrder,
      Boolean active,
      Boolean isNew) {
    if (categoryCode != null) this.categoryCode = categoryCode;
    if (categoryName != null) this.categoryName = categoryName;
    if (title != null) this.title = title;
    if (content != null) this.content = content;
    if (publishedAt != null) this.publishedAt = publishedAt;
    if (sortOrder != null) this.sortOrder = sortOrder;
    if (active != null) this.active = active;
    if (isNew != null) this.isNew = isNew;
  }
}
