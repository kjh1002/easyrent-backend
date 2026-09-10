package com.easyrent.backend.domain.v1.home.entity;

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
@Table(name = "home_benefits")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class HomeBenefit extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  /** 아이콘 URL (nginx 배포) 예: https://easyrent.example.com/ad/heart-icon.svg */
  @Column(nullable = false, length = 255)
  private String iconUrl;

  /** 혜택 제목 예: "월세 수수료" */
  @Column(nullable = false, length = 100)
  private String title;

  /** 혜택 설명 예: "최대 50,000원 상당" */
  @Column(nullable = false, length = 255)
  private String description;

  /** 활성화 여부 */
  @Column(nullable = false, name = "is_active")
  private Boolean isActive;

  /** 표시 순서 */
  @Column(nullable = false, name = "display_order")
  private Integer displayOrder;

  @Builder
  public HomeBenefit(
      String iconUrl, String title, String description, Boolean isActive, Integer displayOrder) {
    this.iconUrl = iconUrl;
    this.title = title;
    this.description = description;
    this.isActive = isActive;
    this.displayOrder = displayOrder;
  }
}
