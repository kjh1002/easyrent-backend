package com.easyrent.backend.domain.v1.payment.entity;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.coupon.entity.Coupon;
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
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "payments")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Payment extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "contract_id", nullable = false)
  private Contract contract;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "coupon_id")
  private Coupon coupon;

  @Column(nullable = false, unique = true, length = 50, name = "order_id")
  private String orderId;

  @Column(length = 100, name = "order_name")
  private String orderName;

  @Column(length = 100, name = "pg_transaction_id")
  private String pgTransactionId;

  @Enumerated(EnumType.STRING)
  @Column(length = 20)
  private PaymentMethod method = PaymentMethod.CARD;

  @Column(length = 20, name = "card_number")
  private String cardNumber;

  @Column(length = 50, name = "approval_number")
  private String approvalNumber;

  public void applyCardApproval(String cardNo, String cardName, String approveNo, String months) {
    if (cardNo != null && !cardNo.isBlank()) {
      this.cardNumber = cardNo.length() > 20 ? cardNo.substring(cardNo.length() - 20) : cardNo;
    }
    if (cardName != null && !cardName.isBlank()) {
      this.cardCompany = cardName.length() > 50 ? cardName.substring(0, 50) : cardName;
    }
    if (approveNo != null && !approveNo.isBlank()) {
      this.approvalNumber = approveNo.length() > 50 ? approveNo.substring(0, 50) : approveNo;
    }
    if (months != null && months.matches("\\d{1,2}")) {
      this.installmentMonths = Integer.parseInt(months);
    }
  }

  @Column(length = 50, name = "card_company")
  private String cardCompany;

  @Column(name = "installment_months")
  private Integer installmentMonths = 0;

  @Column(name = "base_amount", precision = 15, scale = 0)
  private BigDecimal baseAmount;

  @Column(name = "coupon_discount", precision = 15, scale = 0)
  private BigDecimal couponDiscount = BigDecimal.ZERO;

  @Column(name = "point_discount", precision = 15, scale = 0)
  private BigDecimal pointDiscount = BigDecimal.ZERO;

  @Column(name = "fee", precision = 15, scale = 0)
  private BigDecimal fee = BigDecimal.ZERO;

  @Column(name = "pre_settlement_fee", precision = 15, scale = 0)
  private BigDecimal preSettlementFee = BigDecimal.ZERO;

  @Column(nullable = false, name = "pre_settlement")
  private boolean preSettlement = false;

  @Column(nullable = false, name = "final_amount", precision = 15, scale = 0)
  private BigDecimal finalAmount;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private PaymentStatus status = PaymentStatus.PENDING;

  @Column(length = 500, name = "receipt_url")
  private String receiptUrl;

  @Column(name = "approved_at")
  private LocalDateTime approvedAt;

  @Column(name = "transferred_at")
  private LocalDateTime transferredAt;

  @Column(name = "cancelled_at")
  private LocalDateTime cancelledAt;

  /**
   * 사용자 취소 요청이 PG(다날) 취소 실패로 보류된 시각. null 이 아니고 cancelledAt 이 null 이면 "취소 처리 중" — 임대인 송금을 막고 어드민이
   * 재시도/수동 처리한다.
   */
  @Column(name = "cancel_requested_at")
  private LocalDateTime cancelRequestedAt;

  public boolean isCancelPending() {
    return cancelRequestedAt != null && cancelledAt == null;
  }

  /** 결제 준비 시점의 납부(송금)일 — 결제 후 계약 날짜를 바꿔 취소 기한·선정산 판정을 우회하지 못하게 고정한다. */
  @Column(name = "due_date")
  private java.time.LocalDate dueDate;

  @Column(length = 64, name = "payout_fingerprint")
  private String payoutFingerprint;

  /**
   * 빅스페이먼츠 이체확인증 파일 URL. 계약서와 동일 패턴 — OCI 비공개 버킷의 object URL 을 평문으로 저장하고, 열람 시 단기 읽기 PAR 을 발급한다. 앱
   * 레벨 파일 암호화는 하지 않는다(계약서와 동일 등급, OCI 기본 암호화 의존). null = 아직 미첨부.
   */
  @Column(length = 2048, name = "transfer_receipt_url")
  private String transferReceiptUrl;

  /** 빅스페이먼츠 결제코드(송금 식별자). 이체확인증과 함께 증빙으로 기록. null = 미기록. */
  @Column(length = 100, name = "bigs_payment_code")
  private String bigsPaymentCode;

  /** 이체확인증/결제코드가 첨부(또는 교체)된 시각. */
  @Column(name = "receipt_uploaded_at")
  private LocalDateTime receiptUploadedAt;

  @Column(name = "transfer_failed_at")
  private LocalDateTime transferFailedAt;

  @Column(length = 200, name = "transfer_fail_reason")
  private String transferFailReason;

  /**
   * 이체확인증/결제코드 증빙 세팅(또는 교체). 전달된 값 중 non-null 만 반영하며, 하나라도 반영되면 receiptUploadedAt 을 갱신한다. 송금완료 시
   * 첨부/나중 첨부 모두 이 메서드를 재사용.
   */
  public void attachTransferReceipt(String transferReceiptUrl, String bigsPaymentCode) {
    boolean changed = false;
    if (transferReceiptUrl != null && !transferReceiptUrl.isBlank()) {
      this.transferReceiptUrl = transferReceiptUrl;
      changed = true;
    }
    if (bigsPaymentCode != null && !bigsPaymentCode.isBlank()) {
      this.bigsPaymentCode = bigsPaymentCode;
      changed = true;
    }
    if (changed) {
      this.receiptUploadedAt = LocalDateTime.now();
    }
  }

  @Builder
  public Payment(
      User user,
      Contract contract,
      Coupon coupon,
      String orderId,
      String orderName,
      BigDecimal baseAmount,
      BigDecimal couponDiscount,
      BigDecimal pointDiscount,
      BigDecimal fee,
      BigDecimal preSettlementFee,
      boolean preSettlement,
      BigDecimal finalAmount) {
    this.user = user;
    this.contract = contract;
    this.coupon = coupon;
    this.orderId = orderId;
    this.orderName = orderName;
    this.baseAmount = baseAmount;
    this.couponDiscount = couponDiscount != null ? couponDiscount : BigDecimal.ZERO;
    this.pointDiscount = pointDiscount != null ? pointDiscount : BigDecimal.ZERO;
    this.fee = fee != null ? fee : BigDecimal.ZERO;
    this.preSettlementFee = preSettlementFee != null ? preSettlementFee : BigDecimal.ZERO;
    this.preSettlement = preSettlement;
    this.finalAmount = finalAmount;
  }

  public enum PaymentMethod {
    CARD,
    TRANSFER
  }

  public enum PaymentStatus {
    PENDING,
    COMPLETED,
    FAILED,
    /** 결제 취소 — 결제일 D-1 23:00 KST 이전에만 가능. 이전엔 REFUNDED 로 부르던 상태. */
    CANCELED
  }

  /** 보존 기간 만료 파기 — 카드·영수증·주문명(주소 포함 가능) 등 식별 정보를 지운다. 금액·일자·주문번호는 남는다. */
  public void destroyPii() {
    this.orderName = null;
    this.cardNumber = null;
    this.approvalNumber = null;
    this.cardCompany = null;
    this.receiptUrl = null;
    this.transferReceiptUrl = null;
  }
}
