package com.easyrent.backend.global.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/** API 에러 코드 - HTTP 상태, 코드명, 클라이언트 메시지 */
@Getter
public enum ErrorCode {
  // 공통
  UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "인증이 필요합니다."),
  FORBIDDEN(HttpStatus.FORBIDDEN, "FORBIDDEN", "접근 권한이 없습니다."),
  RESOURCE_NOT_FOUND(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "요청한 리소스를 찾을 수 없습니다."),
  INTERNAL_SERVER_ERROR(
      HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_SERVER_ERROR", "서버 오류가 발생했습니다. 잠시 후 다시 시도해주세요."),

  // 인증
  INVALID_PROVIDER(HttpStatus.BAD_REQUEST, "INVALID_PROVIDER", "지원하지 않는 소셜 로그인입니다."),
  OAUTH_FAILED(HttpStatus.BAD_GATEWAY, "OAUTH_FAILED", "소셜 로그인에 실패했습니다. 잠시 후 다시 시도해주세요."),
  TOO_MANY_REQUESTS(
      HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_REQUESTS", "너무 많은 요청입니다. 1분 후 다시 시도하세요."),
  INVALID_CODE(HttpStatus.BAD_REQUEST, "INVALID_CODE", "인증번호가 일치하지 않습니다."),
  CODE_EXPIRED(HttpStatus.GONE, "CODE_EXPIRED", "인증번호가 만료되었습니다. 다시 요청하세요."),
  SMS_TOO_MANY_ATTEMPTS(
      HttpStatus.TOO_MANY_REQUESTS, "SMS_TOO_MANY_ATTEMPTS", "인증 시도 횟수를 초과했습니다. 인증번호를 다시 요청하세요."),
  PHONE_ALREADY_EXISTS(HttpStatus.CONFLICT, "PHONE_ALREADY_EXISTS", "이미 가입된 전화번호입니다."),
  ALREADY_REGISTERED_OTHER_SOCIAL(
      HttpStatus.CONFLICT,
      "ALREADY_REGISTERED_OTHER_SOCIAL",
      "다른 소셜 계정으로 이미 가입하신 적이 있어요. 가입 시 사용했던 소셜 계정으로 로그인해주세요."),
  SIGNUP_ALREADY_COMPLETED(HttpStatus.CONFLICT, "SIGNUP_ALREADY_COMPLETED", "이미 가입이 완료된 계정이에요."),
  MINOR_NOT_ALLOWED(HttpStatus.FORBIDDEN, "MINOR_NOT_ALLOWED", "만 19세 미만은 가입할 수 없어요."),
  INVALID_VERIFY_TOKEN(HttpStatus.BAD_REQUEST, "INVALID_VERIFY_TOKEN", "전화번호 인증이 필요합니다."),
  SMS_SEND_FAILED(HttpStatus.BAD_GATEWAY, "SMS_SEND_FAILED", "인증번호 발송에 실패했습니다. 잠시 후 다시 시도해주세요."),
  USER_NOT_FOUND(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "가입되지 않은 사용자입니다."),
  USER_DELETED(HttpStatus.FORBIDDEN, "USER_DELETED", "탈퇴한 계정입니다."),
  USER_SUSPENDED(HttpStatus.FORBIDDEN, "USER_SUSPENDED", "정지된 계정입니다. 자세한 내용은 고객센터로 문의하세요."),
  ADMIN_LOGIN_FAILED(HttpStatus.UNAUTHORIZED, "ADMIN_LOGIN_FAILED", "아이디 또는 비밀번호가 올바르지 않습니다."),
  AUDIT_LOG_FAILED(
      HttpStatus.INTERNAL_SERVER_ERROR,
      "AUDIT_LOG_FAILED",
      "열람 기록을 남기지 못해 정보를 표시할 수 없습니다. 잠시 후 다시 시도해주세요."),
  ADMIN_LOGIN_LOCKED(
      HttpStatus.TOO_MANY_REQUESTS, "ADMIN_LOGIN_LOCKED", "로그인 시도 횟수를 초과했습니다. 잠시 후 다시 시도하세요."),
  ADMIN_SESSION_LIMIT(
      HttpStatus.FORBIDDEN, "ADMIN_SESSION_LIMIT", "로그인 후 8시간이 지나 연장할 수 없습니다. 다시 로그인해 주세요."),
  ADMIN_OTP_INVALID(HttpStatus.UNAUTHORIZED, "ADMIN_OTP_INVALID", "인증 코드가 올바르지 않습니다."),
  ADMIN_USERNAME_TAKEN(HttpStatus.CONFLICT, "ADMIN_USERNAME_TAKEN", "이미 사용 중인 관리자 아이디입니다."),
  ADMIN_2FA_NOT_READY(HttpStatus.BAD_REQUEST, "ADMIN_2FA_NOT_READY", "2단계 인증 설정이 시작되지 않았습니다."),
  INVALID_REFRESH_TOKEN(HttpStatus.UNAUTHORIZED, "INVALID_REFRESH_TOKEN", "유효하지 않은 리프레시 토큰입니다."),
  TOKEN_EXPIRED(HttpStatus.UNAUTHORIZED, "TOKEN_EXPIRED", "액세스 토큰이 만료되었습니다."),
  INVALID_TOKEN(HttpStatus.UNAUTHORIZED, "INVALID_TOKEN", "유효하지 않은 토큰입니다."),

  // 계약
  INVALID_CONTRACT_PERIOD(
      HttpStatus.BAD_REQUEST, "INVALID_CONTRACT_PERIOD", "계약 종료일은 시작일보다 이후여야 합니다."),
  INVALID_PAYMENT_DAY(HttpStatus.BAD_REQUEST, "INVALID_PAYMENT_DAY", "결제일은 1~28일 사이여야 합니다."),
  CONTRACT_NOT_FOUND(HttpStatus.NOT_FOUND, "CONTRACT_NOT_FOUND", "계약을 찾을 수 없습니다."),
  INVALID_CONTRACT_REVIEW_STATE(
      HttpStatus.BAD_REQUEST, "INVALID_CONTRACT_REVIEW_STATE", "수동 검수 대상 계약이 아닙니다. (AI 보류 상태가 아님)"),
  CONTRACT_PAYOUT_FIX_REQUIRED(
      HttpStatus.BAD_REQUEST,
      "CONTRACT_PAYOUT_FIX_REQUIRED",
      "임대인 계좌로 송금하지 못했어요. 계좌 정보를 확인하고 수정해 주세요."),
  CONTRACT_PAYOUT_CANCEL_REQUIRED(
      HttpStatus.BAD_REQUEST,
      "CONTRACT_PAYOUT_CANCEL_REQUIRED",
      "송금하지 못한 결제를 먼저 취소한 뒤 계좌 정보를 수정해 주세요."),
  PAYMENT_ALREADY_IN_PROGRESS(
      HttpStatus.BAD_REQUEST,
      "PAYMENT_ALREADY_IN_PROGRESS",
      "이미 결제가 진행 중인 계약입니다. 송금 완료 후 다시 시도해주세요."),
  CONTRACT_REJECT_PAYMENT_IN_PROGRESS(
      HttpStatus.BAD_REQUEST,
      "CONTRACT_REJECT_PAYMENT_IN_PROGRESS",
      "결제가 진행된 계약은 검수 반려로 취소할 수 없습니다. 결제 취소 또는 계약 강제 해지를 이용하세요."),
  INVALID_INPUT(HttpStatus.BAD_REQUEST, "INVALID_INPUT", "요청 값이 올바르지 않습니다."),
  MARKETING_SMS_QUIET_HOURS(
      HttpStatus.BAD_REQUEST,
      "MARKETING_SMS_QUIET_HOURS",
      "오후 9시부터 다음 날 오전 8시까지는 광고 문자를 보낼 수 없습니다."),
  MARKETING_SMS_NOT_CONFIGURED(
      HttpStatus.INTERNAL_SERVER_ERROR,
      "MARKETING_SMS_NOT_CONFIGURED",
      "광고 문자 발신번호 또는 무료 수신거부 번호가 설정되지 않았습니다."),
  CANNOT_MODIFY_EXPIRED_CONTRACT(
      HttpStatus.BAD_REQUEST, "CANNOT_MODIFY_EXPIRED_CONTRACT", "만료된 계약은 수정할 수 없습니다."),
  CONTRACT_PAYOUT_LOCKED(
      HttpStatus.BAD_REQUEST,
      "CONTRACT_PAYOUT_LOCKED",
      "송금 진행 중이거나 송금 완료된 계약은 수정할 수 없습니다. 송금 완료 다음 날부터 수정할 수 있습니다."),
  CONTRACT_DELETE_PAYMENT_IN_PROGRESS(
      HttpStatus.BAD_REQUEST,
      "CONTRACT_DELETE_PAYMENT_IN_PROGRESS",
      "결제가 진행 중인 계약은 삭제할 수 없습니다. 거래 내역에서 결제를 먼저 취소해주세요."),
  PENDING_PAYMENT_EXISTS(
      HttpStatus.BAD_REQUEST, "PENDING_PAYMENT_EXISTS", "처리 중인 결제가 있어 계약을 해지할 수 없습니다."),
  CONTRACT_NOT_DELETABLE(
      HttpStatus.BAD_REQUEST,
      "CONTRACT_NOT_DELETABLE",
      "현재 상태에서는 계약을 삭제·취소할 수 없습니다. 등록 완료 전(DRAFT/REGISTERED)이거나 납부일 대기(SCHEDULED) 상태에서만 가능합니다."),
  CONTRACT_NOT_VERIFIED(
      HttpStatus.BAD_REQUEST, "CONTRACT_NOT_VERIFIED", "검수가 완료되지 않은 계약은 결제할 수 없습니다."),
  CONTRACT_NOT_PAYABLE(
      HttpStatus.BAD_REQUEST, "CONTRACT_NOT_PAYABLE", "반려되었거나 해지된 계약은 결제할 수 없습니다."),
  INVALID_FILE_TYPE(
      HttpStatus.BAD_REQUEST, "INVALID_FILE_TYPE", "JPG, PNG, WEBP, HEIC, PDF 파일만 업로드 가능합니다."),
  FILE_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "FILE_TOO_LARGE", "파일 크기는 20MB 이하여야 합니다."),

  // 결제
  INSUFFICIENT_POINTS(HttpStatus.BAD_REQUEST, "INSUFFICIENT_POINTS", "보유 포인트가 부족합니다."),
  COUPON_NOT_APPLICABLE(HttpStatus.BAD_REQUEST, "COUPON_NOT_APPLICABLE", "쿠폰 사용 조건을 충족하지 않습니다."),
  AMOUNT_MISMATCH(HttpStatus.BAD_REQUEST, "AMOUNT_MISMATCH", "결제 금액이 일치하지 않습니다."),
  PAYMENT_DATE_CHANGED(
      HttpStatus.BAD_REQUEST, "PAYMENT_DATE_CHANGED", "결제일이 변경되었습니다. 처음부터 다시 시도해주세요."),
  PAYMENT_CONTRACT_CHANGED(
      HttpStatus.BAD_REQUEST,
      "PAYMENT_CONTRACT_CHANGED",
      "결제 준비 후 임대인 정보 또는 금액이 변경되었습니다. 처음부터 다시 시도해주세요."),
  SAME_DAY_PAYMENT_CLOSED(
      HttpStatus.BAD_REQUEST, "SAME_DAY_PAYMENT_CLOSED", "당일 송금 마감 시간(23:30)이 지나 결제할 수 없습니다."),
  PRESETTLEMENT_UNAVAILABLE(
      HttpStatus.BAD_REQUEST,
      "PRESETTLEMENT_UNAVAILABLE",
      "납부일 당일이거나 납부일까지 은행 영업일이 없어 결제할 수 없습니다. 납부일 전 영업일까지 결제해 주세요."),
  PAYMENT_NOT_FOUND(HttpStatus.NOT_FOUND, "PAYMENT_NOT_FOUND", "결제를 찾을 수 없습니다."),
  RECEIPT_NOT_FOUND(HttpStatus.NOT_FOUND, "RECEIPT_NOT_FOUND", "영수증이 생성되지 않았습니다."),
  INVALID_POINT_AMOUNT(HttpStatus.BAD_REQUEST, "INVALID_POINT_AMOUNT", "포인트는 100원 단위로만 사용 가능합니다."),
  PG_APPROVE_FAILED(HttpStatus.BAD_GATEWAY, "PG_APPROVE_FAILED", "결제 승인에 실패했습니다. 잠시 후 다시 시도해주세요."),
  PG_CANCEL_FAILED(HttpStatus.BAD_GATEWAY, "PG_CANCEL_FAILED", "결제 취소에 실패했습니다. 잠시 후 다시 시도해주세요."),
  PAYMENT_NOT_CANCELABLE(
      HttpStatus.BAD_REQUEST, "PAYMENT_NOT_CANCELABLE", "현재 상태의 결제는 취소할 수 없습니다."),
  PAYMENT_NOT_TRANSFERABLE(
      HttpStatus.BAD_REQUEST, "PAYMENT_NOT_TRANSFERABLE", "현재 상태의 결제는 송금 완료 처리할 수 없습니다."),

  // 지급대행(빅스페이먼츠 이체)
  TRANSFER_NOT_CONFIGURED(
      HttpStatus.SERVICE_UNAVAILABLE, "TRANSFER_NOT_CONFIGURED", "지급대행 연동이 아직 설정되지 않았습니다."),
  TRANSFER_REGISTER_FAILED(
      HttpStatus.BAD_GATEWAY, "TRANSFER_REGISTER_FAILED", "이체 등록에 실패했습니다. 잠시 후 다시 시도해주세요."),
  TRANSFER_CERTIFICATE_FAILED(
      HttpStatus.BAD_GATEWAY, "TRANSFER_CERTIFICATE_FAILED", "이체 확인증 조회에 실패했습니다."),
  TRANSFER_RESERVATION_QUERY_FAILED(
      HttpStatus.BAD_GATEWAY, "TRANSFER_RESERVATION_QUERY_FAILED", "예약 이체 조회에 실패했습니다."),
  TRANSFER_CANCEL_FAILED(HttpStatus.BAD_GATEWAY, "TRANSFER_CANCEL_FAILED", "예약 이체 취소에 실패했습니다."),
  TRANSFER_BANK_UNSUPPORTED(
      HttpStatus.BAD_REQUEST, "TRANSFER_BANK_UNSUPPORTED", "지급대행 이체를 지원하지 않는 수취 은행입니다."),
  TRANSFER_OPERATOR_UNKNOWN(
      HttpStatus.BAD_REQUEST, "TRANSFER_OPERATOR_UNKNOWN", "등록되지 않은 이체 요청자입니다."),
  TRANSFER_NOT_RELEASABLE(HttpStatus.CONFLICT, "TRANSFER_NOT_RELEASABLE", "해제할 수 있는 이체 등록이 없습니다."),
  TRANSFER_ALREADY_REQUESTED(
      HttpStatus.CONFLICT, "TRANSFER_ALREADY_REQUESTED", "이미 이체가 등록된 결제입니다."),

  // 쿠폰
  COUPON_NOT_FOUND(HttpStatus.BAD_REQUEST, "COUPON_NOT_FOUND", "유효하지 않은 쿠폰 코드입니다."),
  COUPON_EXPIRED(HttpStatus.BAD_REQUEST, "COUPON_EXPIRED", "만료된 쿠폰입니다."),
  MIN_ORDER_AMOUNT_NOT_MET(
      HttpStatus.BAD_REQUEST, "MIN_ORDER_AMOUNT_NOT_MET", "최소 주문 금액을 충족하지 않습니다."),
  COUPON_ALREADY_USED(HttpStatus.BAD_REQUEST, "COUPON_ALREADY_USED", "이미 사용된 쿠폰입니다."),
  COUPON_CODE_ALREADY_EXISTS(
      HttpStatus.CONFLICT, "COUPON_CODE_ALREADY_EXISTS", "이미 존재하는 쿠폰 코드입니다."),

  // 탈퇴
  WITHDRAWAL_NOT_ALLOWED(HttpStatus.BAD_REQUEST, "WITHDRAWAL_NOT_ALLOWED", "탈퇴할 수 없습니다."),
  WITHDRAWN_USER_NOT_RESTORABLE(
      HttpStatus.CONFLICT, "WITHDRAWN_USER_NOT_RESTORABLE", "탈퇴한 회원은 다시 활성화할 수 없습니다."),
  REJOIN_BLOCKED(
      HttpStatus.FORBIDDEN, "REJOIN_BLOCKED", "탈퇴 이력이 있는 번호로는 재가입할 수 없습니다. 고객센터로 문의해 주세요."),
  ACTIVE_CONTRACT_EXISTS(
      HttpStatus.BAD_REQUEST, "ACTIVE_CONTRACT_EXISTS", "진행 중인 계약이 있어 탈퇴 처리할 수 없습니다."),

  // 환불
  REFUND_NOT_FOUND(HttpStatus.NOT_FOUND, "REFUND_NOT_FOUND", "환불 요청을 찾을 수 없습니다."),

  // 알림 템플릿
  TEMPLATE_NOT_FOUND(HttpStatus.NOT_FOUND, "TEMPLATE_NOT_FOUND", "알림 템플릿을 찾을 수 없습니다."),
  DUPLICATE_TEMPLATE_CODE(HttpStatus.CONFLICT, "DUPLICATE_TEMPLATE_CODE", "이미 존재하는 템플릿 코드입니다."),

  // 약관
  TERMS_NOT_FOUND(HttpStatus.NOT_FOUND, "TERMS_NOT_FOUND", "약관을 찾을 수 없습니다."),

  // 월세 로또
  LOTTO_LINE_NOT_FOUND(HttpStatus.NOT_FOUND, "LOTTO_LINE_NOT_FOUND", "저장된 로또 줄을 찾을 수 없습니다."),
  INVALID_LOTTO_DATE(
      HttpStatus.BAD_REQUEST, "INVALID_LOTTO_DATE", "유효하지 않은 날짜 형식입니다. (YYYY-MM-DD)"),

  // 돈 계산기
  MONEY_CALC_RECORD_NOT_FOUND(
      HttpStatus.NOT_FOUND, "MONEY_CALC_RECORD_NOT_FOUND", "해당 월의 계산 기록이 없습니다."),
  INVALID_LOAD_CANDIDATE_TYPE(
      HttpStatus.BAD_REQUEST,
      "INVALID_LOAD_CANDIDATE_TYPE",
      "불러오기 항목은 rent 또는 maintenance만 지원합니다."),

  // 가스비 예측
  GAS_BILL_RECORD_NOT_FOUND(
      HttpStatus.NOT_FOUND, "GAS_BILL_RECORD_NOT_FOUND", "가스비 기록을 찾을 수 없습니다."),
  INVALID_GAS_BILL_MONTH(
      HttpStatus.BAD_REQUEST, "INVALID_GAS_BILL_MONTH", "유효하지 않은 월 형식입니다. (YYYY-MM)");

  private final HttpStatus status;
  private final String code;
  private final String message;

  ErrorCode(HttpStatus status, String code, String message) {
    this.status = status;
    this.code = code;
    this.message = message;
  }
}
