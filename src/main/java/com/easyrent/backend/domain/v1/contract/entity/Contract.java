package com.easyrent.backend.domain.v1.contract.entity;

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
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "contracts")
@Getter
@Setter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Contract extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  /** 임차인 이름 */
  @Column(length = 50, name = "tenant_name")
  private String tenantName;

  @Column(nullable = false, length = 50, name = "landlord_name")
  private String landlordName;

  @Column(length = 20, name = "landlord_phone")
  private String landlordPhone;

  /** 집주인 은행명 */
  @Column(length = 50, name = "landlord_bank_name")
  private String landlordBankName;

  /** 집주인 계좌번호 (AES 암호화 저장) */
  @Column(length = 500, name = "landlord_account_number")
  private String landlordAccountNumber;

  /**
   * landlordAccountNumber 를 암호화한 키의 버전 (로테이션 추적).
   *
   * <p>legacy row 는 null 일 수 있으며 null 은 버전 1 로 간주한다.
   */
  @Column(name = "key_version")
  private Integer keyVersion = 1;

  /** 예금주명 (집주인과 다를 수 있음) */
  @Column(length = 50, name = "landlord_depositor_name")
  private String landlordDepositorName;

  @Column(nullable = false, length = 255, name = "property_address")
  private String propertyAddress;

  /** 상세주소 (예: 104동 102호). null 가능(선택) */
  @Column(length = 100, name = "property_address_detail", nullable = true)
  private String propertyAddressDetail;

  /** 주소 별칭 (예: 우리 집) */
  @Column(length = 50, name = "property_address_alias")
  private String propertyAddressAlias;

  @Column(name = "is_corporate")
  private Boolean isCorporate = false;

  /** 건물 유형 (예: 아파트, 오피스텔) */
  @Column(length = 20, name = "property_type")
  private String propertyType;

  @Column(nullable = false, name = "rent_amount", precision = 15, scale = 0)
  private BigDecimal rentAmount;

  @Column(name = "management_fee", precision = 15, scale = 0)
  private BigDecimal managementFee = BigDecimal.ZERO;

  /** 계약서 상 월세 금액 (실제 월세와 다를 수 있음) */
  @Column(name = "contract_rent_amount", precision = 15, scale = 0)
  private BigDecimal contractRentAmount;

  /** 보증금 (만원 단위 X, 원 단위). 미입력 가능 — 보증금 없는 단기·월세 전용 계약. */
  @Column(name = "deposit", precision = 15, scale = 0)
  private BigDecimal deposit;

  /** 임대차 계약 시작일. 어드민 검수·만료 알림용. legacy row 는 null 가능. */
  @Column(name = "contract_start_date")
  private LocalDate contractStartDate;

  /** 임대차 계약 종료일. 어드민 검수·만료 알림용. legacy row 는 null 가능. */
  @Column(name = "contract_end_date")
  private LocalDate contractEndDate;

  /** 계약 연장 여부 */
  @Column(name = "is_extended")
  private Boolean isExtended = false;

  @Column(name = "discount_rate", precision = 5, scale = 2)
  private BigDecimal discountRate = BigDecimal.ZERO;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20, name = "payment_type")
  private PaymentType paymentType;

  @Column(name = "payment_day")
  private Integer paymentDay;

  @Column(name = "next_payment_date")
  private LocalDate nextPaymentDate;

  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 20)
  private ContractStatus status = ContractStatus.DRAFT;

  /** 검수 단계. AI 자동 통과/실패 + 관리자 수동 승인/반려를 표현. */
  @Enumerated(EnumType.STRING)
  @Column(nullable = false, length = 30, name = "review_stage")
  private ReviewStage reviewStage = ReviewStage.PENDING;

  /** AI 자동 검수 실패 사유 (Gemini가 반환한 메시지). 관리자 검수 시 컨텍스트로 노출. */
  @Column(length = 500, name = "ai_fail_reason")
  private String aiFailReason;

  /**
   * 최신 분석 요청 시각. create / update(needsReVerification) 시 갱신. 워커가 stale job 식별용으로 사용 — job.createdAt
   * 이 이 값 이전이면 사용자가 이미 새 분석을 요청한 것이므로 해당 job 결과를 contract 에 적용하지 않는다.
   */
  @Column(name = "last_analysis_requested_at")
  private Instant lastAnalysisRequestedAt;

  /** 수동 검수 처리 시각 (승인/반려 모두). */
  @Column(name = "reviewed_at")
  private LocalDateTime reviewedAt;

  /** 수동 검수 처리한 관리자 ID. */
  @Column(name = "reviewed_by")
  private Long reviewedBy;

  /** 수동 검수 코멘트 — 승인 시 선택, 반려 시 사용자에게 노출되는 사유. */
  @Column(length = 500, name = "review_comment")
  private String reviewComment;

  @Column(name = "renewal_count")
  private Integer renewalCount = 0;

  @Column(nullable = false, name = "auto_renewal")
  private Boolean autoRenewal = true;

  @Column(length = 2048, name = "contract_file_url")
  private String contractFileUrl;

  /** 계약 연장 확인서 파일 URL */
  @Column(length = 2048, name = "extension_file_url")
  private String extensionFileUrl;

  /** 사업자 등록증 파일 URL */
  @Column(length = 2048, name = "business_file_url")
  private String businessFileUrl;

  @Column(nullable = false, name = "lease_verified")
  private boolean leaseVerified = false;

  @Column(nullable = false, name = "business_verified")
  private boolean businessVerified = false;

  @Column(nullable = false, name = "extension_verified")
  private boolean extensionVerified = false;

  @Column(nullable = false, name = "payout_fix_required")
  private boolean payoutFixRequired = false;

  @Column(name = "complex_id")
  private Long complexId;

  public void assignComplex(Long complexId) {
    this.complexId = complexId;
  }

  @Column(name = "cancelled_at")
  private LocalDateTime cancelledAt;

  @Column(nullable = false)
  private Boolean deleted = false;

  /** 법정 보존 기간(5년)이 끝나 개인정보를 파기한 시각. null = 미파기. */
  @Column(name = "pii_destroyed_at")
  private LocalDateTime piiDestroyedAt;

  /** 보존 기간 만료 파기 — 금액·일자 등 통계성 값만 남기고 식별 정보와 파일 참조를 지운다. 파일 자체는 호출부가 먼저 삭제한다. */
  public void destroyPii(LocalDateTime now) {
    this.tenantName = null;
    this.landlordName = "파기";
    this.landlordPhone = null;
    this.landlordBankName = null;
    this.landlordAccountNumber = null;
    this.landlordDepositorName = null;
    this.propertyAddress = "파기";
    this.propertyAddressDetail = null;
    this.propertyAddressAlias = null;
    this.contractFileUrl = null;
    this.extensionFileUrl = null;
    this.businessFileUrl = null;
    this.piiDestroyedAt = now;
  }

  @Builder
  public Contract(
      User user,
      String tenantName,
      String landlordName,
      String landlordPhone,
      String landlordBankName,
      String landlordAccountNumber,
      String landlordDepositorName,
      String propertyAddress,
      String propertyAddressAlias,
      Boolean isCorporate,
      String propertyType,
      BigDecimal rentAmount,
      BigDecimal managementFee,
      BigDecimal contractRentAmount,
      Boolean isExtended,
      PaymentType paymentType,
      Integer paymentDay,
      String contractFileUrl,
      String extensionFileUrl,
      String businessFileUrl) {
    this.user = user;
    this.tenantName = tenantName;
    this.landlordName = landlordName;
    this.landlordPhone = landlordPhone;
    this.landlordBankName = landlordBankName;
    this.landlordAccountNumber = landlordAccountNumber;
    this.landlordDepositorName = landlordDepositorName;
    this.propertyAddress = propertyAddress;
    this.propertyAddressAlias = propertyAddressAlias;
    this.isCorporate = isCorporate != null ? isCorporate : false;
    this.propertyType = propertyType;
    this.rentAmount = rentAmount;
    this.managementFee = managementFee != null ? managementFee : BigDecimal.ZERO;
    this.contractRentAmount = contractRentAmount;
    this.isExtended = isExtended != null ? isExtended : false;
    this.paymentType = paymentType;
    this.paymentDay = paymentDay;
    this.contractFileUrl = contractFileUrl;
    this.extensionFileUrl = extensionFileUrl;
    this.businessFileUrl = businessFileUrl;
  }

  public enum PaymentType {
    /** 일회성 결제 */
    ONE_TIME,
    /** 정기 결제 (매월 자동) */
    RECURRING
  }

  public enum ContractStatus {
    /** 월세등록 중 이탈 (등록 진행 중) */
    DRAFT,
    /** 월세등록 완료, 결제 미진행 */
    REGISTERED,
    /** 월세등록 완료, 수동 검수 요청 */
    REVIEW_PENDING,
    /** 등록/결제 완료, 납부일 대기 */
    SCHEDULED,
    /** 납부일 당일, 관리자 송금 진행 중 (송금 완료 API 호출 전까지 유지) */
    TRANSFERRING,
    /** 납부 완료 (관리자 송금 완료 API 호출 시 전이, 다음 날 자정 REGISTERED로 복귀) */
    PAID,
    /** 결제 취소 */
    CANCELLED
  }

  public enum ReviewStage {
    /** 분석 전 / 큐 대기. */
    PENDING,
    /** AI(Gemini) 자동 검수 통과. */
    AUTO_PASSED,
    /** AI 자동 검수 실패 → 관리자 수동 검수 대기 (보류). */
    AUTO_FAILED,
    /** 관리자 수동 검수 승인. */
    MANUAL_APPROVED,
    /** 관리자 수동 검수 반려. */
    MANUAL_REJECTED
  }
}
