package com.easyrent.backend.domain.v1.coupon.service;

import com.easyrent.backend.domain.v1.coupon.CouponInitializer;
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
import com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentStatus;
import com.easyrent.backend.domain.v1.payment.repository.PaymentRepository;
import com.easyrent.backend.domain.v1.payment.service.CouponDiscountService;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 사용자 쿠폰 조회, 쿠폰 검증, 결제 시 쿠폰 사용 */
@Service
@RequiredArgsConstructor
public class CouponService {

  private final CouponRepository couponRepository;
  private final UserCouponRepository userCouponRepository;
  private final CouponDiscountService couponDiscountService;
  private final PaymentRepository paymentRepository;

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
            // 비활성 쿠폰은 신규 선택 목록에서 제외하되 이미 사용한 이력은 유지한다.
            .filter(
                uc ->
                    uc.getStatus() != UserCouponStatus.ISSUED
                        || Boolean.TRUE.equals(uc.getCoupon().getIsActive()))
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

    // 신규 가입 쿠폰은 첫 결제에만 — 결제 화면 자동 적용 단계에서 걸러야 사용자가 수동 해제하지 않아도 된다.
    if (CouponInitializer.SIGNUP_COUPON_CODE.equals(coupon.getCouponCode())
        && paymentRepository.existsByUserIdAndStatus(userId, PaymentStatus.COMPLETED)) {
      throw new CustomException(
          ErrorCode.COUPON_NOT_APPLICABLE, Map.of("message", "신규 가입 쿠폰은 첫 결제에만 사용할 수 있어요."));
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

  /** 승인(PG confirm) 전 확인: 발급받은 미사용 쿠폰이 있고 개별 만료일도 지나지 않았는지. */
  @Transactional(readOnly = true)
  public void assertUsable(Long userId, Long couponId) {
    UserCoupon userCoupon =
        userCouponRepository
            .findFirstByUserIdAndCouponIdAndStatus(userId, couponId, UserCouponStatus.ISSUED)
            .orElseThrow(() -> new CustomException(ErrorCode.COUPON_NOT_FOUND));
    if (userCoupon.getValidUntil() != null
        && LocalDateTime.now().isAfter(userCoupon.getValidUntil())) {
      throw new CustomException(ErrorCode.COUPON_EXPIRED);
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
