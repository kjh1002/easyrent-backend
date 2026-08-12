package com.easyrent.backend.domain.v1.terms.entity;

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
@Table(name = "TermsAgreements")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TermsAgreement extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Integer id;

  /**
   * 약관 코드
   *
   * <p>예: SERVICE, PRIVACY, ELECTRONIC_FINANCE, MARKETING, LOCATION, REFUND_POLICY, COUPON_POLICY,
   * POINT_POLICY
   */
  @Column(nullable = false, length = 50, unique = true)
  private String code;

  /**
   * 약관 카테고리
   *
   * <p>예: REQUIRED(필수 약관), OPTIONAL(선택 약관), POLICY(정책/안내)
   */
  @Column(nullable = false, length = 20)
  private String category;

  @Column(nullable = false, length = 100)
  private String title;

  @Column(nullable = false, name = "is_required")
  private Boolean isRequired;

  @Column(nullable = false, length = 10)
  private String version;

  @Column(nullable = false, name = "is_active")
  private Boolean isActive;

  @Column(nullable = false, columnDefinition = "TEXT")
  private String content;

  @Builder
  public TermsAgreement(
      String code,
      String category,
      String title,
      Boolean isRequired,
      String version,
      Boolean isActive,
      String content) {
    this.code = code;
    this.category = category;
    this.title = title;
    this.isRequired = isRequired;
    this.version = version;
    this.isActive = isActive;
    this.content = content;
  }

  public void update(
      String code,
      String category,
      String title,
      Boolean isRequired,
      String version,
      Boolean isActive,
      String content) {
    if (code != null) {
      this.code = code;
    }
    if (category != null) {
      this.category = category;
    }
    if (title != null) {
      this.title = title;
    }
    if (isRequired != null) {
      this.isRequired = isRequired;
    }
    if (version != null) {
      this.version = version;
    }
    if (isActive != null) {
      this.isActive = isActive;
    }
    if (content != null) {
      this.content = content;
    }
  }
}
