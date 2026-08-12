package com.easyrent.backend.domain.v1.payment.entity;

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
import java.math.BigDecimal;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "refunds")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Refund extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "payment_id", nullable = false)
  private Payment payment;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @Column(nullable = false, name = "refund_amount", precision = 15, scale = 0)
  private BigDecimal refundAmount;

  @Enumerated(EnumType.STRING)
  @Column(length = 20, name = "refund_type")
  private RefundType refundType;

  @Column(length = 500, name = "refund_reason")
  private String refundReason;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private RefundStatus status = RefundStatus.REQUESTED;

  @Column(name = "requested_by")
  private Long requestedBy;

  @Column(length = 500, name = "admin_memo")
  private String adminMemo;

  @Builder
  public Refund(
      Payment payment,
      User user,
      BigDecimal refundAmount,
      RefundType refundType,
      String refundReason,
      Long requestedBy) {
    this.payment = payment;
    this.user = user;
    this.refundAmount = refundAmount;
    this.refundType = refundType;
    this.refundReason = refundReason;
    this.requestedBy = requestedBy;
  }

  public enum RefundType {
    FULL,
    PARTIAL
  }

  public enum RefundStatus {
    REQUESTED,
    PROCESSING,
    COMPLETED,
    REJECTED
  }
}
