package com.easyrent.backend.domain.v1.payment.entity;

import com.easyrent.backend.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * 빅스페이먼츠 이체(지급대행) 등록 1건의 추적 레코드. 결제 1건당 임대인 이체 1건을 등록하며, 실패 시 재등록하면 새 row 가 쌓인다(감사 이력 보존).
 *
 * <p>수취 계좌번호·예금주 등 PII 는 여기 저장하지 않는다 — 원본은 Contract(암호화)에 있고, 여기는 매칭·추적용 식별자와 금액만 둔다.
 */
@Entity
@Table(
    name = "transfer_requests",
    indexes = {
      @Index(name = "idx_transfer_requests_bigs_request_id", columnList = "bigs_request_id"),
      @Index(name = "idx_transfer_requests_payment_id", columnList = "payment_id")
    })
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class TransferRequest extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "payment_id", nullable = false)
  private Payment payment;

  /** 빅스 등록 응답의 requestId — 웹훅 매칭 키. */
  @Column(nullable = false, length = 64, name = "bigs_request_id")
  private String bigsRequestId;

  /** 등록 시 보낸 clientNote(= 결제 orderId). 웹훅 data[].clientNote 와 대조한다. */
  @Column(nullable = false, length = 50, name = "client_note")
  private String clientNote;

  /** 임대인에게 보낸 이체 금액(월세+관리비). */
  @Column(nullable = false, precision = 15, scale = 0)
  private BigDecimal amount;

  /** 수취 은행 코드(3자리). */
  @Column(nullable = false, length = 3, name = "bank_code")
  private String bankCode;

  /** 예약 이체 실행 예정 일시. 즉시(다중) 이체 등록이면 null. */
  @Column(name = "reserved_transfer_at")
  private LocalDateTime reservedTransferAt;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private TransferStatus status = TransferStatus.REGISTERED;

  /** 웹훅으로 받은 이체 거래 ID — 확인증 조회에 사용. */
  @Column(length = 100, name = "transfer_transaction_id")
  private String transferTransactionId;

  /** 실패 시 빅스가 보낸 사유(description). */
  @Column(length = 255, name = "fail_reason")
  private String failReason;

  /** 조회해 온 이체 확인증 URL(빅스 발급). Payment.transferReceiptUrl 에도 복사된다. */
  @Column(length = 2048, name = "certificate_url")
  private String certificateUrl;

  /** 웹훅으로 결과가 확정된 시각. */
  @Column(name = "resolved_at")
  private LocalDateTime resolvedAt;

  @Builder
  public TransferRequest(
      Payment payment,
      String bigsRequestId,
      String clientNote,
      BigDecimal amount,
      String bankCode,
      LocalDateTime reservedTransferAt) {
    this.payment = payment;
    this.bigsRequestId = bigsRequestId;
    this.clientNote = clientNote;
    this.amount = amount;
    this.bankCode = bankCode;
    this.reservedTransferAt = reservedTransferAt;
  }

  public void markSuccess(String transferTransactionId) {
    this.status = TransferStatus.SUCCESS;
    this.transferTransactionId = transferTransactionId;
    this.resolvedAt = LocalDateTime.now();
  }

  public void markFailed(String transferTransactionId, String failReason) {
    this.status = TransferStatus.FAILED;
    this.transferTransactionId = transferTransactionId;
    this.failReason = failReason;
    this.resolvedAt = LocalDateTime.now();
  }

  public void markCanceled() {
    this.status = TransferStatus.CANCELED;
    this.resolvedAt = LocalDateTime.now();
  }

  public void attachCertificateUrl(String certificateUrl) {
    this.certificateUrl = certificateUrl;
  }

  public boolean isResolved() {
    return status != TransferStatus.REGISTERED;
  }

  public enum TransferStatus {
    /** 빅스에 등록 완료, 결과 웹훅 대기. */
    REGISTERED,
    /** 이체 성공(웹훅 수신). */
    SUCCESS,
    /** 이체 실패(웹훅 수신) — 계좌 확인 후 재등록 필요. */
    FAILED,
    /** 예약 이체 실행 전 취소. */
    CANCELED
  }
}
