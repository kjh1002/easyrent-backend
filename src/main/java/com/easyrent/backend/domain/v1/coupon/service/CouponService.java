package com.easyrent.backend.domain.v1.coupon.service;

import com.easyrent.backend.domain.v1.coupon.dto.CouponListResponse;
import com.easyrent.backend.domain.v1.coupon.dto.CouponPageResponse;
import com.easyrent.backend.domain.v1.coupon.dto.CouponValidateRequest;
import com.easyrent.backend.domain.v1.coupon.dto.CouponValidateResponse;
import com.easyrent.backend.domain.v1.coupon.entity.Coupon;
import com.easyrent.backend.domain.v1.coupon.entity.UserCoupon;
import com.easyrent.backend.domain.v1.coupon.entity.UserCoupon.UserCouponStatus;
import com.easyrent.backend.domain.v1.coupon.repository.CouponRepository;
import com.easyrent.backend.domain.v1.coupon.repository.UserCouponRepository;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.payment.service.CouponDiscountService;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 사용자 쿠폰 조회, 쿠폰 검증, 결제 시 쿠폰 사용 */
@Service
@RequiredArgsConstructor
public class CouponService {

  private static final String SIGNUP_COUPON_CODE = "SIGNUP_FEE_05";

  private final CouponRepository couponRepository;
  private final UserCouponRepository userCouponRepository;
  private final UserRepository userRepository;
  private final CouponDiscountService couponDiscountService;

  @Value("${easyrent.icon-base-url:https://easyrent.example.com/ad}")
  private String iconBaseUrl;

  public CouponListResponse getCouponDetail(Long userId, Long userCouponId) {
    UserCoupon userCoupon =
        userCouponRepository
            .findById(userCouponId)
            .orElseThrow(() -> new CustomException(ErrorCode.COUPON_NOT_FOUND));

    if (!userCoupon.getUser().getId().equals(userId)) {
      throw new CustomException(ErrorCode.COUPON_NOT_FOUND);
    }

    return CouponListResponse.builder()
        .id(userCoupon.getId())
        .couponId(userCoupon.getCoupon().getId())
        .couponCode(userCoupon.getCoupon().getCouponCode())
        .couponName(userCoupon.getCoupon().getCouponName())
        .discountType(userCoupon.getCoupon().getDiscountType().name())
        .discountValue(userCoupon.getCoupon().getDiscountValue())
        .minOrderAmount(userCoupon.getCoupon().getMinOrderAmount())
        .status(userCoupon.getStatus().name())
        .issuedAt(userCoupon.getCreatedAt())
        .validUntil(
            userCoupon.getValidUntil() != null
                ? userCoupon.getValidUntil()
                : (userCoupon.getCoupon().getValidUntil() != null
                    ? userCoupon.getCoupon().getValidUntil()
                    : null))
        .iconUrl(buildIconUrl(userCoupon.getCoupon().getIconName()))
        .build();
  }

  public CouponPageResponse getCoupons(Long userId, UserCouponStatus status) {
    List<UserCoupon> userCoupons = userCouponRepository.findByUserIdAndStatus(userId, status);
    java.time.LocalDateTime now = java.time.LocalDateTime.now();

    // 만료된 쿠폰은 목록에 노출하지 않음 (user_coupon.validUntil 또는 coupon.validUntil 기준)
    List<CouponListResponse> coupons =
        userCoupons.stream()
            .filter(
                uc -> {
                  java.time.LocalDateTime until =
                      uc.getValidUntil() != null
                          ? uc.getValidUntil()
                          : uc.getCoupon().getValidUntil();
                  return until == null || !until.isBefore(now);
                })
            .map(
                uc ->
                    CouponListResponse.builder()
                        .id(uc.getId())
                        .couponId(uc.getCoupon().getId())
                        .couponCode(uc.getCoupon().getCouponCode())
                        .couponName(uc.getCoupon().getCouponName())
                        .discountType(uc.getCoupon().getDiscountType().name())
                        .discountValue(uc.getCoupon().getDiscountValue())
                        .minOrderAmount(uc.getCoupon().getMinOrderAmount())
                        .status(uc.getStatus().name())
                        .issuedAt(uc.getCreatedAt())
                        .validUntil(
                            uc.getValidUntil() != null
                                ? uc.getValidUntil()
                                : (uc.getCoupon().getValidUntil() != null
                                    ? uc.getCoupon().getValidUntil()
                                    : null))
                        .iconUrl(buildIconUrl(uc.getCoupon().getIconName()))
                        .build())
            .toList();

    return CouponPageResponse.builder().coupons(coupons).totalCount(coupons.size()).build();
  }

  /** 사용 또는 만료된 쿠폰을 최근 withinDays 일 이내만 조회 (기본 7일) */
  public CouponPageResponse getUsedOrExpiredCoupons(Long userId, int withinDays) {
    LocalDateTime now = LocalDateTime.now();
    LocalDateTime since = now.minusDays(withinDays);
    List<UserCoupon> userCoupons =
        userCouponRepository.findUsedOrExpiredSince(
            userId, since, now, UserCouponStatus.USED, UserCouponStatus.ISSUED);

    List<CouponListResponse> coupons =
        userCoupons.stream()
            .map(
                uc ->
                    CouponListResponse.builder()
                        .id(uc.getId())
                        .couponId(uc.getCoupon().getId())
                        .couponCode(uc.getCoupon().getCouponCode())
                        .couponName(uc.getCoupon().getCouponName())
                        .discountType(uc.getCoupon().getDiscountType().name())
                        .discountValue(uc.getCoupon().getDiscountValue())
                        .minOrderAmount(uc.getCoupon().getMinOrderAmount())
                        .status(uc.getStatus().name())
                        .issuedAt(uc.getCreatedAt())
                        .validUntil(
                            uc.getValidUntil() != null
                                ? uc.getValidUntil()
                                : (uc.getCoupon().getValidUntil() != null
                                    ? uc.getCoupon().getValidUntil()
                                    : null))
                        .iconUrl(buildIconUrl(uc.getCoupon().getIconName()))
                        .build())
            .toList();

    return CouponPageResponse.builder().coupons(coupons).totalCount(coupons.size()).build();
  }

  @Transactional
  public CouponValidateResponse validateCoupon(Long userId, CouponValidateRequest request) {
    Coupon coupon =
        couponRepository
            .findByCouponCode(request.getCouponCode())
            .orElseThrow(() -> new CustomException(ErrorCode.COUPON_NOT_FOUND));

    // 신규 가입 축하 쿠폰: 가입 시 미발급된 경우(과거 데이터/이슈) validate 시점에 보강 발급
    if (SIGNUP_COUPON_CODE.equals(coupon.getCouponCode())
        && coupon.getIsActive()
        && !userCouponRepository.existsByUserIdAndCouponId(userId, coupon.getId())) {
      userRepository
          .findByIdAndDeletedFalse(userId)
          .filter(User::getSignupCompleted)
          .ifPresent(
              user ->
                  userCouponRepository.save(
                      UserCoupon.builder()
                          .user(user)
                          .coupon(coupon)
                          .validUntil(coupon.getValidUntil())
                          .build()));
    }

    try {
      BigDecimal discountAmount =
          couponDiscountService.calculateCouponDiscount(
              userId, coupon.getId(), request.getAmount());
      BigDecimal finalAmount = request.getAmount().subtract(discountAmount);

      return CouponValidateResponse.builder()
          .isValid(true)
          .couponId(coupon.getId())
          .couponName(coupon.getCouponName())
          .discountType(coupon.getDiscountType().name())
          .discountValue(coupon.getDiscountValue())
          .discountAmount(discountAmount)
          .finalAmount(finalAmount)
          .build();
    } catch (CustomException e) {
      throw e;
    }
  }

  /** 결제 성공 시 호출: UserCoupon ISSUED → USED 전환, Coupon.usedCount 증가 */
  @Transactional
  public void consume(Long userId, Long couponId, Payment payment) {
    UserCoupon userCoupon =
        userCouponRepository
            .findFirstByUserIdAndCouponIdAndStatus(userId, couponId, UserCouponStatus.ISSUED)
            .orElseThrow(() -> new CustomException(ErrorCode.COUPON_NOT_FOUND));

    userCoupon.setStatus(UserCouponStatus.USED);
    userCoupon.setPayment(payment);
    userCoupon.setUsedAt(LocalDateTime.now());
    userCouponRepository.save(userCoupon);

    Coupon coupon = userCoupon.getCoupon();
    coupon.setUsedCount(coupon.getUsedCount() + 1);
    couponRepository.save(coupon);
  }

  /** 결제 취소 시 호출: 해당 Payment 에 묶여 USED 상태인 쿠폰을 ISSUED 로 되돌린다. */
  @Transactional
  public void revertConsumption(Long paymentId) {
    userCouponRepository
        .findByPayment_Id(paymentId)
        .ifPresent(
            userCoupon -> {
              if (userCoupon.getStatus() != UserCouponStatus.USED) {
                return;
              }
              userCoupon.setStatus(UserCouponStatus.ISSUED);
              userCoupon.setPayment(null);
              userCoupon.setUsedAt(null);
              userCouponRepository.save(userCoupon);

              Coupon coupon = userCoupon.getCoupon();
              int next = Math.max(0, coupon.getUsedCount() - 1);
              coupon.setUsedCount(next);
              couponRepository.save(coupon);
            });
  }

  private String buildIconUrl(String iconName) {
    if (iconName == null || iconName.isBlank()) {
      return null;
    }
    String base = iconBaseUrl.endsWith("/") ? iconBaseUrl : iconBaseUrl + "/";
    return base + iconName;
  }
}
