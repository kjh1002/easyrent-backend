package com.easyrent.backend.domain.v1.user.service;

import com.easyrent.backend.domain.v1.auth.service.SmsService;
import com.easyrent.backend.domain.v1.user.dto.DeviceTokenRequest;
import com.easyrent.backend.domain.v1.user.dto.NotificationSettingsRequest;
import com.easyrent.backend.domain.v1.user.dto.NotificationSettingsResponse;
import com.easyrent.backend.domain.v1.user.dto.ReferralCodeCheckResponse;
import com.easyrent.backend.domain.v1.user.dto.ReferralResponse;
import com.easyrent.backend.domain.v1.user.dto.UserMeResponse;
import com.easyrent.backend.domain.v1.user.dto.UserUpdateRequest;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.entity.UserPhoneHmacListener;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.domain.v1.user.repository.WithdrawalLogRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 사용자 프로필, 알림 설정, 추천인 정보 조회/수정 */
@Service
@RequiredArgsConstructor
public class UserService {

  private static final int REFERRER_POINTS =
      2000; // ReferralRewardService.REFERRER_POINTS 와 동일 (친구 첫 송금 완료 시 지급)

  @Value("${easyrent.referral.base-url:https://easyrent.example.com}")
  private String referralBaseUrl;

  private final UserRepository userRepository;
  private final WithdrawalLogRepository withdrawalLogRepository;
  private final SmsService smsService;
  private final MarketingConsentService marketingConsentService;

  public UserMeResponse getMe(Long userId) {
    User user =
        userRepository
            .findByIdAndDeletedFalse(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    return toUserMeResponse(user);
  }

  @Transactional
  public UserMeResponse updateMe(Long userId, UserUpdateRequest request) {
    User user =
        userRepository
            .findByIdAndDeletedFalse(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    if (request.getName() != null) {
      user.setName(request.getName());
    }
    if (request.getDisplayName() != null) {
      user.setDisplayName(request.getDisplayName());
    }
    if (request.getEmail() != null) {
      user.setEmail(request.getEmail());
    }
    if (request.getPhone() != null) {
      // 번호 변경은 SMS 인증 필수 + 다른 활성 회원의 번호 불가. 인증 없이 아무 번호나 저장할 수 있으면 원래 번호를 비워 두고
      // 그 번호로 다른 계정을 만들 수 있다. (옛 번호의 가입 혜택 이력은 benefit_grants 에 남아 재수령도 막힌다)
      smsService.validateVerifyToken(request.getVerifyToken());
      String phone = request.getPhone().replaceAll("\\D", "");
      if (!phone.equals(smsService.getPhoneFromVerifyToken(request.getVerifyToken()))) {
        throw new CustomException(ErrorCode.INVALID_VERIFY_TOKEN);
      }
      Long me = user.getId();
      if (userRepository
          .findByPhoneAndDeletedFalse(phone)
          .filter(other -> !other.getId().equals(me))
          .isPresent()) {
        throw new CustomException(ErrorCode.PHONE_ALREADY_EXISTS);
      }
      user.setPhone(phone);
    }
    if (request.getBirth() != null) {
      user.setBirthDate(request.getBirth());
    }
    try {
      user = userRepository.saveAndFlush(user); // users.phone_hmac UNIQUE — 동시 변경 경합
    } catch (DataIntegrityViolationException e) {
      if (UserPhoneHmacListener.isDuplicatePhone(e)) {
        throw new CustomException(ErrorCode.PHONE_ALREADY_EXISTS);
      }
      throw e;
    }

    return UserMeResponse.builder()
        .id(user.getId())
        .email(user.getEmail())
        .name(user.getName())
        .displayName(user.getDisplayName())
        .phone(user.getPhone())
        .birth(user.getBirthDate())
        .updatedAt(user.getUpdatedAt())
        .build();
  }

  public NotificationSettingsResponse getNotificationSettings(Long userId) {
    User user =
        userRepository
            .findByIdAndDeletedFalse(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    return NotificationSettingsResponse.builder()
        .notificationPayment3days(user.getNotificationPayment3days())
        .notificationPayment1day(user.getNotificationPayment1day())
        .notificationPaymentComplete(user.getNotificationPaymentComplete())
        .notificationPaymentFail(user.getNotificationPaymentFail())
        .notificationPaymentChange(user.getNotificationPaymentChange())
        .notificationCouponExpire(user.getNotificationCouponExpire())
        .notificationEvent(user.getNotificationEvent())
        .notificationAnnouncement(user.getNotificationAnnouncement())
        .notificationMarketing(user.getNotificationMarketing())
        .build();
  }

  @Transactional
  public com.easyrent.backend.domain.v1.user.dto.NotificationSettingsUpdateResponse
      updateNotificationSettings(Long userId, NotificationSettingsRequest request) {
    User user =
        userRepository
            .findByIdAndDeletedFalse(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    if (request.getNotificationPayment3days() != null) {
      user.setNotificationPayment3days(request.getNotificationPayment3days());
    }
    if (request.getNotificationPayment1day() != null) {
      user.setNotificationPayment1day(request.getNotificationPayment1day());
    }
    if (request.getNotificationPaymentComplete() != null) {
      user.setNotificationPaymentComplete(request.getNotificationPaymentComplete());
    }
    if (request.getNotificationPaymentFail() != null) {
      user.setNotificationPaymentFail(request.getNotificationPaymentFail());
    }
    if (request.getNotificationPaymentChange() != null) {
      user.setNotificationPaymentChange(request.getNotificationPaymentChange());
    }
    if (request.getNotificationCouponExpire() != null) {
      user.setNotificationCouponExpire(request.getNotificationCouponExpire());
    }
    if (request.getNotificationEvent() != null) {
      user.setNotificationEvent(request.getNotificationEvent());
    }
    if (request.getNotificationAnnouncement() != null) {
      user.setNotificationAnnouncement(request.getNotificationAnnouncement());
    }
    if (request.getNotificationMarketing() != null
        && !request.getNotificationMarketing().equals(user.getNotificationMarketing())) {
      marketingConsentService.change(user, request.getNotificationMarketing());
    }
    userRepository.save(user);

    return com.easyrent.backend.domain.v1.user.dto.NotificationSettingsUpdateResponse.builder()
        .message("알림 설정이 변경되었습니다.")
        .settings(getNotificationSettings(userId))
        .build();
  }

  @Transactional
  public void registerDeviceToken(Long userId, DeviceTokenRequest request) {
    User user =
        userRepository
            .findByIdAndDeletedFalse(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    user.setDeviceToken(request.getDeviceToken());
    userRepository.save(user);
  }

  public ReferralResponse getReferral(Long userId) {
    User user =
        userRepository
            .findByIdAndDeletedFalse(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    int referredCount = (int) userRepository.countByReferredBy(user.getId());
    // 보상은 친구의 첫 결제 송금 완료 시 지급되므로, 실제 지급된 친구 수 기준
    int earnedPoints =
        (int) userRepository.countByReferredByAndReferralRewardedAtIsNotNull(user.getId())
            * REFERRER_POINTS;

    String referralLink = referralBaseUrl + "/invite/" + user.getReferralCode();

    return ReferralResponse.builder()
        .referralCode(user.getReferralCode())
        .referralLink(referralLink)
        .referredCount(referredCount)
        .earnedPoints(earnedPoints)
        .build();
  }

  /**
   * 추천인 코드 유효성 검사.
   *
   * <ul>
   *   <li>valid: 코드 자체가 존재하고 owner 가 활성인지
   *   <li>applicableForCurrentUser: 현재 사용자(userId)가 코드를 적용받을 수 있는지. 재가입자(과거 탈퇴 이력) 또는 자기 자신의 코드면
   *       false
   *   <li>reason: applicableForCurrentUser=false 일 때 사용자에게 보여줄 문구
   * </ul>
   */
  public ReferralCodeCheckResponse checkReferralCode(String code, Long currentUserId) {
    ReferralCodeCheckResponse resp = new ReferralCodeCheckResponse();
    if (code == null || code.isBlank()) {
      resp.setValid(false);
      return resp;
    }
    var ownerOpt = userRepository.findByReferralCodeAndDeletedFalse(code);
    resp.setValid(ownerOpt.isPresent());
    if (!ownerOpt.isPresent()) {
      return resp;
    }
    if (currentUserId != null) {
      if (ownerOpt.get().getId().equals(currentUserId)) {
        resp.setApplicableForCurrentUser(false);
        resp.setReason("본인 추천인 코드는 사용할 수 없어요.");
        return resp;
      }
      if (withdrawalLogRepository.existsByUser_Id(currentUserId)) {
        resp.setApplicableForCurrentUser(false);
        resp.setReason("이미 가입된 내역이 있어 추천인 등록이 불가해요.");
        return resp;
      }
    }
    resp.setApplicableForCurrentUser(true);
    return resp;
  }

  private UserMeResponse toUserMeResponse(User user) {
    UserMeResponse.NotificationSettingsDto settings =
        UserMeResponse.NotificationSettingsDto.builder()
            .payment_3days(user.getNotificationPayment3days())
            .payment_1day(user.getNotificationPayment1day())
            .payment_complete(user.getNotificationPaymentComplete())
            .payment_fail(user.getNotificationPaymentFail())
            .coupon_expire(user.getNotificationCouponExpire())
            .event(user.getNotificationEvent())
            .announcement(user.getNotificationAnnouncement())
            .marketing(user.getNotificationMarketing())
            .build();

    return UserMeResponse.builder()
        .id(user.getId())
        .email(user.getEmail())
        .name(user.getName())
        .displayName(user.getDisplayName())
        .phone(user.getPhone())
        .birth(user.getBirthDate())
        .provider(user.getProvider())
        .pointBalance(user.getPointBalance())
        .referralCode(user.getReferralCode())
        .notificationSettings(settings)
        .signupCompleted(user.getSignupCompleted())
        .createdAt(user.getCreatedAt())
        .lastLoginAt(user.getLastLoginAt())
        .updatedAt(user.getUpdatedAt())
        .build();
  }
}
