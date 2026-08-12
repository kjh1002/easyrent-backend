package com.easyrent.backend.domain.v1.home.entity;

import com.easyrent.backend.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 혜택 페이지 이벤트 엔티티 - 아이콘, 제목, 설명, 상태 태그(상시진행/진행중/종료예정) */
@Entity
@Table(name = "benefit_events")
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BenefitEvent extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  /** 아이콘 URL */
  @Column(nullable = false)
  private String iconUrl;

  /** 제목 */
  @Column(nullable = false, length = 100)
  private String title;

  /** 설명 (부제목) */
  @Column(nullable = false, length = 200)
  private String description;

  /** 상태 태그 (상시진행, 진행중, 종료예정) */
  @Column(nullable = false, length = 20)
  private String badge;

  /** 링크 URL */
  @Column(length = 500)
  private String link;

  /** 표시 순서 */
  @Column(nullable = false)
  private Integer displayOrder;

  /** 활성화 여부 */
  @Column(nullable = false)
  private Boolean isActive;
}
