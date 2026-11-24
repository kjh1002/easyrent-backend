package com.easyrent.backend.domain.v1.admin.entity;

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

/**
 * 관리자 행동 감사 로그 엔티티.
 *
 * <p>관리자의 중요 행동(사용자 강제 탈퇴, 계약 강제 해지, 환불 승인/거부 등)을 기록합니다.
 */
@Entity
@Table(name = "admin_logs")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AdminLog extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, name = "admin_user_id")
  private Long adminUserId;

  @Column(nullable = false, length = 50, name = "action_type")
  private String actionType;

  @Column(length = 100, name = "target_type")
  private String targetType;

  @Column(name = "target_id")
  private Long targetId;

  @Column(length = 500, name = "description")
  private String description;

  @Column(length = 1000, name = "request_detail")
  private String requestDetail;

  /** 접속지 IP — 접속기록 필수 항목(안전성 확보조치 기준). 스케줄러 등 요청 밖에서 남긴 기록은 null. */
  @Column(length = 45, name = "ip_address")
  private String ipAddress;

  @Column(nullable = false, name = "is_read")
  private boolean isRead = false;

  public void markAsRead() {
    this.isRead = true;
  }

  @Builder
  public AdminLog(
      Long adminUserId,
      String actionType,
      String targetType,
      Long targetId,
      String description,
      String requestDetail,
      String ipAddress) {
    this.ipAddress = ipAddress;
    this.adminUserId = adminUserId;
    this.actionType = actionType;
    this.targetType = targetType;
    this.targetId = targetId;
    this.description = description;
    this.requestDetail = requestDetail;
  }

  /** 관리자 행동 유형 */
  public static final class ActionType {
    public static final String DASHBOARD_VIEW = "DASHBOARD_VIEW";
    public static final String USER_LIST = "USER_LIST";
    public static final String USER_DETAIL = "USER_DETAIL";
    public static final String USER_RESTORE = "USER_RESTORE";
    public static final String USER_FORCE_WITHDRAW = "USER_FORCE_WITHDRAW";
    public static final String COUPON_CREATE = "COUPON_CREATE";
    public static final String COUPON_UPDATE = "COUPON_UPDATE";
    public static final String COUPON_ISSUE = "COUPON_ISSUE";
    public static final String REFUND_APPROVE = "REFUND_APPROVE";
    public static final String REFUND_REJECT = "REFUND_REJECT";
    public static final String CONTRACT_FORCE_CANCEL = "CONTRACT_FORCE_CANCEL";
    public static final String CONTRACT_MANUAL_APPROVE = "CONTRACT_MANUAL_APPROVE";
    public static final String CONTRACT_MANUAL_REJECT = "CONTRACT_MANUAL_REJECT";
    public static final String CONTRACT_FILE_VIEW = "CONTRACT_FILE_VIEW";
    public static final String PAYMENT_LIST = "PAYMENT_LIST";
    public static final String PAYMENT_TRANSFER_COMPLETE = "PAYMENT_TRANSFER_COMPLETE";
    public static final String PAYMENT_TRANSFER_FAIL = "PAYMENT_TRANSFER_FAIL";
    public static final String PAYMENT_TRANSFER_REGISTER = "PAYMENT_TRANSFER_REGISTER";
    public static final String PAYMENT_TRANSFER_RELEASE = "PAYMENT_TRANSFER_RELEASE";
    public static final String PAYMENT_RECEIPT_ATTACH = "PAYMENT_RECEIPT_ATTACH";
    public static final String PAYMENT_RECEIPT_VIEW = "PAYMENT_RECEIPT_VIEW";
    public static final String MARKETING_SMS_SEND = "MARKETING_SMS_SEND";
    public static final String ALIMTALK_TEST_SEND = "ALIMTALK_TEST_SEND";

    /** 회원 정지·정지 해제 (탈퇴·복구는 USER_FORCE_WITHDRAW / USER_RESTORE). */
    public static final String USER_STATUS_CHANGE = "USER_STATUS_CHANGE";

    /** 관리자 접속 및 권한 부여·변경·말소 기록 (접속 1년, 권한 3년 이상 보관 대상 — 이 테이블은 삭제하지 않는다). */
    public static final String ADMIN_LOGIN = "ADMIN_LOGIN";

    public static final String ADMIN_LOGIN_FAIL = "ADMIN_LOGIN_FAIL";
    public static final String ADMIN_LOGOUT = "ADMIN_LOGOUT";
    public static final String CONSOLE_DATA_VIEW = "CONSOLE_DATA_VIEW";

    public static final String ADMIN_ACCOUNT_CREATE = "ADMIN_ACCOUNT_CREATE";
    public static final String ADMIN_ROLE_CHANGE = "ADMIN_ROLE_CHANGE";
    public static final String COMPLEX_CHANGE = "COMPLEX_CHANGE";
    public static final String ADMIN_ENABLED_CHANGE = "ADMIN_ENABLED_CHANGE";
    public static final String ADMIN_PASSWORD_RESET = "ADMIN_PASSWORD_RESET";

    /** 민감정보(PII/금융) 열람 — 상세화면 블러 해제 시 기록 (PIPA 대응). */
    public static final String PII_ACCESS = "PII_ACCESS";

    private ActionType() {}
  }

  /**
   * PII 열람 감사의 대상 유형. {@link #targetType} 값으로 저장된다.
   *
   * <p>어드민 상세화면에서 블러 처리된 민감 섹션을 열람할 때, 어떤 종류의 데이터를 봤는지 구분한다.
   */
  public static final class PiiTargetType {
    public static final String PAYMENT_DETAIL = "PAYMENT_DETAIL";
    public static final String MEMBER_DETAIL = "MEMBER_DETAIL";
    public static final String CONTRACT = "CONTRACT";
    public static final String LANDLORD_ACCOUNT = "LANDLORD_ACCOUNT";
    public static final String TENANT_INFO = "TENANT_INFO";
    public static final String MEMBER_EXPORT = "MEMBER_EXPORT";
    public static final String CONTRACT_EXPORT = "CONTRACT_EXPORT";
    public static final String TRANSACTION_EXPORT = "TRANSACTION_EXPORT";

    private PiiTargetType() {}
  }
}
