package com.easyrent.backend.domain.v1.payment.service;

import com.easyrent.backend.domain.v1.coupon.entity.Coupon;
import com.easyrent.backend.domain.v1.coupon.entity.UserCoupon.UserCouponStatus;
import com.easyrent.backend.domain.v1.coupon.repository.CouponRepository;
import com.easyrent.backend.domain.v1.coupon.repository.UserCouponRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** 쿠폰 할인 금액 계산 - PERCENT/FIXED/FEE_FREE 타입 지원, 유효기간/최소금액 검증 */
@Service
@RequiredArgsConstructor
public class CouponDiscountService {

  private final CouponRepository couponRepository;
  private final UserCouponRepository userCouponRepository;

  /** 쿠폰 할인 금액 계산 (결제 준비용) */
  public BigDecimal calculateCouponDiscount(Long userId, Long couponId, BigDecimal baseAmount) {
    if (couponId == null) {
      return BigDecimal.ZERO;
    }

    Coupon coupon =
        couponRepository
            .findById(couponId)
            .orElseThrow(() -> new CustomException(ErrorCode.COUPON_NOT_FOUND));

    if (!coupon.getIsActive()) {
      throw new CustomException(ErrorCode.COUPON_NOT_APPLICABLE);
    }

    LocalDateTime now = LocalDateTime.now();
    if (coupon.getValidFrom() != null && now.isBefore(coupon.getValidFrom())) {
      throw new CustomException(ErrorCode.COUPON_EXPIRED);
    }
    if (coupon.getValidUntil() != null && now.isAfter(coupon.getValidUntil())) {
      throw new CustomException(ErrorCode.COUPON_EXPIRED);
    }

    if (baseAmount.compareTo(coupon.getMinOrderAmount()) < 0) {
      throw new CustomException(
          ErrorCode.COUPON_NOT_APPLICABLE,
          java.util.Map.of(
              "message",
              "이 쿠폰은 최소 주문 금액 "
                  + String.format("%,d", coupon.getMinOrderAmount().intValue())
                  + "원 이상부터 사용 가능합니다."));
    }

    if (userId != null
        && !userCouponRepository.existsByUserIdAndCouponIdAndStatus(
            userId, couponId, UserCouponStatus.ISSUED)) {
      throw new CustomException(ErrorCode.COUPON_NOT_FOUND);
    }

    BigDecimal discount = BigDecimal.ZERO;

    switch (coupon.getDiscountType()) {
      case PERCENT:
        discount =
            baseAmount
                .multiply(
                    coupon
                        .getDiscountValue()
                        .divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP))
                .setScale(0, RoundingMode.DOWN);
        break;
      case FIXED:
        discount = coupon.getDiscountValue();
        break;
      case FEE_FREE:
        discount =
            baseAmount.multiply(new BigDecimal("0.0195")).setScale(0, java.math.RoundingMode.DOWN);
        break;
      case FEE_DISCOUNT:
        discount = BigDecimal.ZERO;
        break;
      default:
        break;
    }

    if (coupon.getMaxDiscountAmount() != null
        && discount.compareTo(coupon.getMaxDiscountAmount()) > 0) {
      discount = coupon.getMaxDiscountAmount();
    }

    return discount;
  }
}
