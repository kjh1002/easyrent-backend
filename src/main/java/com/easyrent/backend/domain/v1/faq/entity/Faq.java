package com.easyrent.backend.domain.v1.faq.entity;

import com.easyrent.backend.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "Faqs")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Faq extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  /** 카테고리 코드 (예: PAYMENT, POINT, COUPON, ACCOUNT, SECURITY 등) */
  @Column(nullable = false, length = 50)
  private String categoryCode;

  /** 카테고리 표시 이름 (예: 결제, 포인트, 쿠폰 등) */
  @Column(nullable = false, length = 50)
  private String categoryName;

  /** 리스트에 보이는 질문 제목 */
  @Column(nullable = false, length = 200)
  private String title;

  /** 상세 화면 본문 내용 (마크다운/텍스트) */
  @Column(nullable = false, columnDefinition = "TEXT")
  private String content;

  /** 노출 순서 (카테고리 내 정렬) */
  @Column(nullable = false)
  private Integer sortOrder;

  /** 노출 여부 */
  @Column(nullable = false)
  private Boolean active;

  @Builder
  public Faq(
      String categoryCode,
      String categoryName,
      String title,
      String content,
      Integer sortOrder,
      Boolean active) {
    this.categoryCode = categoryCode;
    this.categoryName = categoryName;
    this.title = title;
    this.content = content;
    this.sortOrder = sortOrder;
    this.active = active;
  }

  public void update(
      String categoryCode,
      String categoryName,
      String title,
      String content,
      Integer sortOrder,
      Boolean active) {
    if (categoryCode != null) {
      this.categoryCode = categoryCode;
    }
    if (categoryName != null) {
      this.categoryName = categoryName;
    }
    if (title != null) {
      this.title = title;
    }
    if (content != null) {
      this.content = content;
    }
    if (sortOrder != null) {
      this.sortOrder = sortOrder;
    }
    if (active != null) {
      this.active = active;
    }
  }
}
