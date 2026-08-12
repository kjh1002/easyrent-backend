package com.easyrent.backend.domain.v1.point.entity;

import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "points")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Point extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @Column(nullable = false)
  private Integer amount;

  @Column(nullable = false)
  private Integer balance;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20, name = "point_type")
  private PointType pointType;

  @Column(length = 100)
  private String description;

  @Column(name = "related_payment_id")
  private Long relatedPaymentId;

  @Column(name = "expired_at")
  private LocalDateTime expiredAt;

  @Builder
  public Point(
      User user,
      Integer amount,
      Integer balance,
      PointType pointType,
      String description,
      Long relatedPaymentId,
      LocalDateTime expiredAt) {
    this.user = user;
    this.amount = amount;
    this.balance = balance;
    this.pointType = pointType;
    this.description = description;
    this.relatedPaymentId = relatedPaymentId;
    this.expiredAt = expiredAt;
  }

  public enum PointType {
    EARN,
    USE,
    EXPIRE
  }
}
