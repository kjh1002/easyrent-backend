package com.easyrent.backend.domain.v1.admin.service;

import com.easyrent.backend.domain.v1.admin.dto.AdminDeletedUserResponse;
import com.easyrent.backend.domain.v1.admin.dto.AdminForceWithdrawRequest;
import com.easyrent.backend.domain.v1.admin.dto.AdminUserDetailResponse;
import com.easyrent.backend.domain.v1.admin.dto.AdminUserListResponse;
import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.payment.repository.PaymentRepository;
import com.easyrent.backend.domain.v1.point.entity.Point;
import com.easyrent.backend.domain.v1.point.repository.PointRepository;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.entity.UserPhoneHmacListener;
import com.easyrent.backend.domain.v1.user.entity.WithdrawalLog;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.domain.v1.user.repository.WithdrawalLogRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.util.MaskingUtil;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AdminUserService {

  private static final int RECOVERY_DAYS = 30;

  /** 활성 계약으로 집계되는 상태 집합 (DRAFT/REVIEW_PENDING/CANCELLED 제외). */
  private static final Set<ContractStatus> ACTIVE_STATUSES =
      Set.of(
          ContractStatus.REGISTERED,
          ContractStatus.SCHEDULED,
          ContractStatus.TRANSFERRING,
          ContractStatus.PAID);

  private final UserRepository userRepository;
  private final AdminLogService adminLogService;
  private final ContractRepository contractRepository;
  private final PaymentRepository paymentRepository;
  private final PointRepository pointRepository;
  private final WithdrawalLogRepository withdrawalLogRepository;

  public Page<AdminUserListResponse> getUsers(String search, String provider, int page, int size) {
    String searchParam = (search != null && !search.isBlank()) ? search : null;
    Pageable pageable = PageRequest.of(page, size);
    Page<User> userPage = userRepository.findAllForAdmin(searchParam, provider, pageable);

    return userPage.map(
        user -> {
          int contractsCount =
              contractRepository
                  .findByUserIdAndStatusInAndDeletedFalse(user.getId(), ACTIVE_STATUSES)
                  .size();
          List<Payment> userPayments =
              paymentRepository.findByUserIdAndStatus(
                  user.getId(), Payment.PaymentStatus.COMPLETED);
          long totalPaymentAmount =
              userPayments.stream().mapToLong(p -> p.getFinalAmount().longValue()).sum();

          return AdminUserListResponse.builder()
              .id(user.getId())
              .email(user.getEmail())
              .name(user.getName())
              .phone(formatPhone(user.getPhone()))
              .provider(user.getProvider())
              .pointBalance(user.getPointBalance())
              .isActive(!user.getDeleted())
              .deleted(user.getDeleted())
              .status(user.getStatus() != null ? user.getStatus().name() : null)
              .contractsCount(contractsCount)
              .paymentsCount(userPayments.size())
              .totalPaymentAmount(totalPaymentAmount)
              .lastLoginAt(user.getLastLoginAt())
              .createdAt(user.getCreatedAt())
              .build();
        });
  }

  public AdminUserDetailResponse getUserDetail(Long userId) {
    User user =
        userRepository
            .findById(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    Map<String, Boolean> notificationSettings = new HashMap<>();
    notificationSettings.put("payment_3days", user.getNotificationPayment3days());
    notificationSettings.put("payment_1day", user.getNotificationPayment1day());
    notificationSettings.put("payment_complete", user.getNotificationPaymentComplete());

    AdminUserDetailResponse.UserDto userDto =
        AdminUserDetailResponse.UserDto.builder()
            .id(user.getId())
            .email(user.getEmail())
            .name(user.getName())
            .phone(formatPhone(user.getPhone()))
            .birth(user.getBirthDate())
            .provider(user.getProvider())
            .providerId(user.getProviderId())
            .pointBalance(user.getPointBalance())
            .referralCode(user.getReferralCode())
            .referredBy(user.getReferredBy())
            .referredCount((int) userRepository.countByReferredBy(user.getId()))
            .isActive(!user.getDeleted())
            .deleted(user.getDeleted())
            .status(user.getStatus() != null ? user.getStatus().name() : null)
            .deviceToken(user.getDeviceToken())
            .notificationSettings(notificationSettings)
            .createdAt(user.getCreatedAt())
            .lastLoginAt(user.getLastLoginAt())
            .build();

    List<Contract> contracts =
        contractRepository.findByUserIdAndStatusInAndDeletedFalse(userId, ACTIVE_STATUSES);

    List<AdminUserDetailResponse.ContractSummaryDto> contractDtos =
        contracts.stream()
            .map(
                c ->
                    AdminUserDetailResponse.ContractSummaryDto.builder()
                        .id(c.getId())
                        .propertyAddress(c.getPropertyAddress())
                        .rentAmount(c.getRentAmount().longValue())
                        .managementFee(
                            c.getManagementFee() != null ? c.getManagementFee().longValue() : 0L)
                        .status(c.getStatus().name())
                        .paymentType(c.getPaymentType().name())
                        .paymentDay(c.getPaymentDay())
                        .nextPaymentDate(c.getNextPaymentDate())
                        .createdAt(c.getCreatedAt())
                        .build())
            .collect(Collectors.toList());

    List<Payment> payments =
        paymentRepository.findByUserIdAndStatus(userId, Payment.PaymentStatus.COMPLETED);
    List<AdminUserDetailResponse.PaymentSummaryDto> paymentDtos =
        payments.stream()
            .map(
                p ->
                    AdminUserDetailResponse.PaymentSummaryDto.builder()
                        .id(p.getId())
                        .orderId(p.getOrderId())
                        .orderName(p.getOrderName())
                        .finalAmount(p.getFinalAmount().longValue())
                        .status(p.getStatus().name())
                        .method(p.getMethod().name())
                        .approvedAt(p.getApprovedAt())
                        .build())
            .collect(Collectors.toList());

    List<Point> points =
        pointRepository
            .findByUser_IdOrderByCreatedAtDesc(userId, PageRequest.of(0, 10))
            .getContent();
    List<AdminUserDetailResponse.PointSummaryDto> pointDtos =
        points.stream()
            .map(
                p ->
                    AdminUserDetailResponse.PointSummaryDto.builder()
                        .id(p.getId())
                        .amount(p.getAmount())
                        .pointType(p.getPointType().name())
                        .description(p.getDescription())
                        .createdAt(p.getCreatedAt())
                        .build())
            .collect(Collectors.toList());

    int earnedPoints =
        points.stream().filter(p -> p.getAmount() > 0).mapToInt(Point::getAmount).sum();
    int usedPoints =
        Math.abs(points.stream().filter(p -> p.getAmount() < 0).mapToInt(Point::getAmount).sum());

    AdminUserDetailResponse.SummaryDto summary =
        AdminUserDetailResponse.SummaryDto.builder()
            .totalContracts(contracts.size())
            .activeContracts(
                (int)
                    contracts.stream()
                        .filter(c -> c.getStatus() == ContractStatus.SCHEDULED)
                        .count())
            .totalPayments(payments.size())
            .totalPaymentAmount(
                payments.stream().mapToLong(p -> p.getFinalAmount().longValue()).sum())
            .earnedPoints(earnedPoints)
            .usedPoints(usedPoints)
            .build();

    return AdminUserDetailResponse.builder()
        .user(userDto)
        .contracts(contractDtos)
        .payments(paymentDtos)
        .points(pointDtos)
        .summary(summary)
        .build();
  }

  public Page<AdminDeletedUserResponse> getDeletedUsers(int page, int size) {
    Pageable pageable = PageRequest.of(page, size);
    Page<User> userPage = userRepository.findByDeletedTrue(pageable);

    return userPage.map(
        user ->
            AdminDeletedUserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .name(user.getName())
                .phone(formatPhone(user.getPhone()))
                .provider(user.getProvider())
                .deleted(true)
                .deletedAt(user.getDeletedAt())
                .withdrawalReason(user.getWithdrawalReason())
                .recoverableUntil(
                    user.getDeletedAt() != null
                        ? user.getDeletedAt().plusDays(RECOVERY_DAYS)
                        : null)
                .build());
  }

  @Transactional
  public Map<String, Object> restoreUser(Long userId) {
    User user =
        userRepository
            .findById(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    if (!user.getDeleted()) {
      throw new CustomException(ErrorCode.RESOURCE_NOT_FOUND);
    }

    WithdrawalLog withdrawalLog =
        withdrawalLogRepository.findFirstByUser_IdOrderByCreatedAtDesc(userId).orElse(null);
    if (withdrawalLog == null) {
      throw new CustomException(ErrorCode.RESTORE_PERIOD_EXPIRED);
    }

    LocalDateTime deletedAt = user.getDeletedAt();
    if (deletedAt == null || deletedAt.plusDays(RECOVERY_DAYS).isBefore(LocalDateTime.now())) {
      throw new CustomException(ErrorCode.RESTORE_PERIOD_EXPIRED);
    }

    // 탈퇴 기간에 다른 회원이 이 번호를 쓰게 됐으면 복구 불가 (활성 번호는 한 계정만 — users.phone_hmac UNIQUE)
    if (withdrawalLog.getPhone() != null
        && userRepository
            .findByPhoneAndDeletedFalse(withdrawalLog.getPhone())
            .filter(other -> !other.getId().equals(user.getId()))
            .isPresent()) {
      throw new CustomException(ErrorCode.PHONE_ALREADY_EXISTS);
    }

    user.setDeleted(false);
    user.setStatus(com.easyrent.backend.domain.v1.user.entity.UserStatus.ACTIVE);
    user.setDeletedAt(null);
    user.setWithdrawalReason(null);
    user.setEmail(withdrawalLog.getEmail());
    user.setPhone(withdrawalLog.getPhone());
    user.setName(withdrawalLog.getName());
    try {
      userRepository.saveAndFlush(user);
    } catch (DataIntegrityViolationException e) {
      if (UserPhoneHmacListener.isDuplicatePhone(e)) {
        throw new CustomException(ErrorCode.PHONE_ALREADY_EXISTS);
      }
      throw e;
    }

    adminLogService.log(
        com.easyrent.backend.domain.v1.admin.entity.AdminLog.ActionType.USER_RESTORE,
        "USER",
        userId,
        "탈퇴 사용자 복구",
        Map.of("userId", userId));

    return Map.of("message", "사용자가 복구되었습니다.", "userId", userId, "restoredAt", LocalDateTime.now());
  }

  @Transactional
  public Map<String, Object> forceWithdraw(Long userId, AdminForceWithdrawRequest request) {
    User user =
        userRepository
            .findById(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    List<Contract> activeContracts =
        contractRepository.findByUserIdAndStatusInAndDeletedFalse(userId, ACTIVE_STATUSES);
    if (!activeContracts.isEmpty()) {
      throw new CustomException(
          ErrorCode.ACTIVE_CONTRACT_EXISTS, Map.of("activeContractsCount", activeContracts.size()));
    }

    LocalDateTime now = LocalDateTime.now();
    String originalPhone = user.getPhone();
    String originalEmail = user.getEmail();
    String originalName = user.getName();
    Integer pointBalance = user.getPointBalance();

    user.setDeleted(true);
    user.setDeletedAt(now);
    user.setWithdrawalReason(request.getReason());
    user.setEmail(MaskingUtil.maskEmail(originalEmail));
    user.setPhone(MaskingUtil.maskPhone(originalPhone));
    user.setName("탈퇴회원");
    user.setDeviceToken(null);
    user.setRefreshToken(null);
    userRepository.save(user);

    withdrawalLogRepository.save(
        WithdrawalLog.builder()
            .user(user)
            .reason(request.getReason())
            .phone(originalPhone)
            .email(originalEmail)
            .name(originalName)
            .pointBalance(pointBalance)
            .build());

    adminLogService.log(
        com.easyrent.backend.domain.v1.admin.entity.AdminLog.ActionType.USER_FORCE_WITHDRAW,
        "USER",
        userId,
        "사용자 강제 탈퇴",
        Map.of("userId", userId, "reason", request.getReason()));

    return Map.of(
        "message",
        "사용자가 강제 탈퇴 처리되었습니다.",
        "userId",
        userId,
        "reason",
        request.getReason(),
        "deletedAt",
        now);
  }

  private String formatPhone(String phone) {
    if (phone == null || phone.length() < 8) {
      return phone;
    }
    if (phone.contains("-")) {
      return phone;
    }
    return phone.substring(0, 3) + "-" + phone.substring(3, 7) + "-" + phone.substring(7);
  }
}
