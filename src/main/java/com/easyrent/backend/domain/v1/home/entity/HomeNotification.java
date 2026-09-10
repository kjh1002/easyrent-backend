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
@Table(name = "home_notifications")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class HomeNotification extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  /** 아이콘 URL (nginx 배포) 예: https://easyrent.example.com/ad/bell-icon.svg */
  @Column(nullable = false, length = 255)
  private String iconUrl;

  /** 라벨 (카테고리) 예: "이벤트", "공지사항" */
  @Column(nullable = false, length = 50)
  private String label;

  /** 공지 제목 예: "위대한! 동의가 나 에일으로 입금" */
  @Column(nullable = false, length = 100)
  private String title;

  /** 공지 설명 예: "지금 바로 시작해보세요" */
  @Column(length = 255)
  private String description;

  /** 활성화 여부 */
  @Column(nullable = false, name = "is_active")
  private Boolean isActive;

  /** 표시 순서 */
  @Column(nullable = false, name = "display_order")
  private Integer displayOrder;

  @Builder
  public HomeNotification(
      String iconUrl,
      String label,
      String title,
      String description,
      Boolean isActive,
      Integer displayOrder) {
    this.iconUrl = iconUrl;
    this.label = label;
    this.title = title;
    this.description = description;
    this.isActive = isActive;
    this.displayOrder = displayOrder;
  }
}
