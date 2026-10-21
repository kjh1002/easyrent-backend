package com.easyrent.backend.domain.v1.user.service;

import com.easyrent.backend.domain.v1.auth.service.SmsService;
import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.domain.v1.coupon.repository.UserCouponRepository;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentStatus;
import com.easyrent.backend.domain.v1.payment.entity.Refund;
import com.easyrent.backend.domain.v1.payment.entity.Refund.RefundStatus;
import com.easyrent.backend.domain.v1.payment.repository.PaymentRepository;
import com.easyrent.backend.domain.v1.payment.repository.RefundRepository;
import com.easyrent.backend.domain.v1.user.dto.RestoreRequest;
import com.easyrent.backend.domain.v1.user.dto.RestoreResponse;
import com.easyrent.backend.domain.v1.user.dto.WithdrawalRequest;
import com.easyrent.backend.domain.v1.user.dto.WithdrawalResponse;
import com.easyrent.backend.domain.v1.user.dto.WithdrawalValidateResponse;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.entity.UserPhoneHmacListener;
import com.easyrent.backend.domain.v1.user.entity.WithdrawalLog;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.domain.v1.user.repository.WithdrawalLogRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.util.MaskingUtil;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 회원 탈퇴 검증, 탈퇴 처리, 30일 이내 복구 */
@Service
@RequiredArgsConstructor
public class WithdrawalService {

  private static final int RECOVERY_DAYS = 30;

  /** 탈퇴 차단 대상이 되는 활성 계약 상태 집합. */
  private static final Set<ContractStatus> ACTIVE_STATUSES =
      Set.of(
          ContractStatus.REGISTERED,
          ContractStatus.SCHEDULED,
          ContractStatus.TRANSFERRING,
          ContractStatus.PAID);

  private final UserRepository userRepository;
  private final ContractRepository contractRepository;
  private final PaymentRepository paymentRepository;
  private final RefundRepository refundRepository;
  private final WithdrawalLogRepository withdrawalLogRepository;
  private final UserCouponRepository userCouponRepository;
  private final SmsService smsService;
  private final PhoneHmacService phoneHmacService;

  public WithdrawalValidateResponse validateWithdrawal(Long userId) {
    User user =
        userRepository
            .findByIdAndDeletedFalse(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    List<String> blockReasons = new ArrayList<>();
    List<String> warnings = new ArrayList<>();

    // 진행 중인 계약/결제/환불 있으면 탈퇴 불가
    List<Contract> activeContracts =
        contractRepository.findByUserIdAndStatusInAndDeletedFalse(userId, ACTIVE_STATUSES);
    if (!activeContracts.isEmpty()) {
      blockReasons.add(String.format("진행 중인 계약이 %d건 있습니다. 계약을 먼저 해지해주세요.", activeContracts.size()));
    }

    List<Payment> pendingPayments =
        paymentRepository.findByUserIdAndStatus(userId, PaymentStatus.PENDING);
    if (!pendingPayments.isEmpty()) {
      blockReasons.add(String.format("처리 중인 결제가 %d건 있습니다. 완료 후 탈퇴 가능합니다.", pendingPayments.size()));
    }

    List<Refund> pendingRefunds =
        refundRepository.findByUser_IdAndStatusIn(
            userId, Arrays.asList(RefundStatus.REQUESTED, RefundStatus.PROCESSING));
    if (!pendingRefunds.isEmpty()) {
      blockReasons.add(String.format("처리 중인 환불이 %d건 있습니다. 완료 후 탈퇴 가능합니다.", pendingRefunds.size()));
    }

    // [포인트 종료 2026-10] 포인트 안내 중단
    // if (user.getPointBalance() > 0) {
    //   warnings.add(String.format("보유 포인트 %,d원이 소멸됩니다.", user.getPointBalance()));
    // }

    long couponCount =
        userCouponRepository.countByUserIdAndStatus(
            userId,
            com.easyrent.backend.domain.v1.coupon.entity.UserCoupon.UserCouponStatus.ISSUED);
    if (couponCount > 0) {
      warnings.add(String.format("보유 쿠폰 %d개가 소멸됩니다.", couponCount));
    }

    boolean canWithdraw = blockReasons.isEmpty();

    return WithdrawalValidateResponse.builder()
        .canWithdraw(canWithdraw)
        .blockReasons(blockReasons)
        .warnings(warnings)
        .build();
  }

  @Transactional
  public WithdrawalResponse withdraw(Long userId, WithdrawalRequest request) {
    WithdrawalValidateResponse validation = validateWithdrawal(userId);
    if (!validation.getCanWithdraw()) {
      throw new CustomException(
          ErrorCode.WITHDRAWAL_NOT_ALLOWED,
          java.util.Map.of("blockReasons", validation.getBlockReasons()));
    }

    User user =
        userRepository
            .findByIdAndDeletedFalse(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    LocalDateTime now = LocalDateTime.now();
    LocalDateTime recoverableUntil = now.plusDays(RECOVERY_DAYS);
    String originalPhone = user.getPhone();
    String originalEmail = user.getEmail();
    String originalName = user.getName();

    user.setDeleted(true);
    user.setStatus(com.easyrent.backend.domain.v1.user.entity.UserStatus.WITHDRAWN);
    user.setDeletedAt(now);
    user.setWithdrawalReason(request.getReason());
    // 개인정보 마스킹 후 저장 (복구 시 WithdrawalLog에서 원본 복원).
    // DB phone 유니크 제약은 폐지, 앱 단(status=ACTIVE)에서 enforce. 마스킹 충돌 무관.
    user.setEmail(MaskingUtil.maskEmail(user.getEmail()));
    user.setPhone(MaskingUtil.maskPhone(user.getPhone()));
    user.setName("탈퇴회원");
    user.setDisplayName(null); // 통장 표시 이름 삭제
    user.setDeviceToken(null);
    user.setRefreshToken(null);
    // PM 요구: 알림 설정 전체 초기화
    user.setNotificationPayment3days(false);
    user.setNotificationPayment1day(false);
    user.setNotificationPaymentComplete(false);
    user.setNotificationPaymentFail(false);
    user.setNotificationPaymentChange(false);
    user.setNotificationCouponExpire(false);
    user.setNotificationEvent(false);
    user.setNotificationAnnouncement(false);
    user.setNotificationMarketing(false);
    // PM 요구: 마케팅/프로필 관련 정보 삭제
    user.setReferralCode(null);
    userRepository.save(user);

    withdrawalLogRepository.save(
        WithdrawalLog.builder()
            .user(user)
            .reason(request.getReason())
            .phone(originalPhone)
            .phoneHmac(phoneHmacService.hmac(originalPhone))
            .email(originalEmail)
            .name(originalName)
            .pointBalance(user.getPointBalance())
            .build());

    return WithdrawalResponse.builder()
        .message("회원 탈퇴가 완료되었습니다. 30일 이내 복구 가능합니다.")
        .deletedAt(now)
        .recoverableUntil(recoverableUntil)
        .build();
  }

  @Transactional
  public RestoreResponse restore(RestoreRequest request) {
    smsService.validateVerifyToken(request.getVerifyToken());
    String phone = smsService.getPhoneFromVerifyToken(request.getVerifyToken());

    if (!phone.equals(request.getPhone())) {
      throw new CustomException(ErrorCode.INVALID_VERIFY_TOKEN);
    }

    WithdrawalLog withdrawalLog =
        withdrawalLogRepository
            .findLatestByPhone(phone)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    User user = withdrawalLog.getUser();

    LocalDateTime deletedAt = user.getDeletedAt();
    if (deletedAt == null || deletedAt.plusDays(RECOVERY_DAYS).isBefore(LocalDateTime.now())) {
      throw new CustomException(
          ErrorCode.RESTORE_PERIOD_EXPIRED, java.util.Map.of("deletedAt", deletedAt));
    }

    // 탈퇴 기간에 다른 회원이 이 번호를 쓰게 됐으면 복구 불가 (활성 번호는 한 계정만 — users.phone_hmac UNIQUE)
    Long restoringId = user.getId();
    if (phone != null
        && userRepository
            .findByPhoneAndDeletedFalse(phone)
            .filter(other -> !other.getId().equals(restoringId))
            .isPresent()) {
      throw new CustomException(ErrorCode.PHONE_ALREADY_EXISTS);
    }

    user.setDeleted(false);
    user.setStatus(com.easyrent.backend.domain.v1.user.entity.UserStatus.ACTIVE);
    user.setDeletedAt(null);
    user.setWithdrawalReason(null);
    user.setEmail(withdrawalLog.getEmail());
    user.setPhone(phone);
    user.setName(withdrawalLog.getName());
    try {
      user = userRepository.saveAndFlush(user);
    } catch (DataIntegrityViolationException e) {
      if (UserPhoneHmacListener.isDuplicatePhone(e)) {
        throw new CustomException(ErrorCode.PHONE_ALREADY_EXISTS);
      }
      throw e;
    }

    LocalDateTime restoredAt = LocalDateTime.now();

    return RestoreResponse.builder()
        .message("계정이 복구되었습니다.")
        .user(
            RestoreResponse.RestoreUserDto.builder()
                .id(user.getId())
                .email(user.getEmail())
                .name(user.getName())
                .restoredAt(restoredAt)
                .build())
        .build();
  }
}
