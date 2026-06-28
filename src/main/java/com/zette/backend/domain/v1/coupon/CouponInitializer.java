package com.zette.backend.domain.v1.coupon;

import com.zette.backend.domain.v1.coupon.entity.Coupon;
import com.zette.backend.domain.v1.coupon.entity.Coupon.DiscountType;
import com.zette.backend.domain.v1.coupon.entity.UserCoupon;
import com.zette.backend.domain.v1.coupon.repository.CouponRepository;
import com.zette.backend.domain.v1.coupon.repository.UserCouponRepository;
import com.zette.backend.domain.v1.user.entity.User;
import com.zette.backend.domain.v1.user.repository.UserRepository;
import jakarta.annotation.PostConstruct;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 쿠폰 시드.
 *
 * <p>카탈로그에는 FEE_DISCOUNT 타입(수수료율 %p 차감)만 둔다. FEE_FREE / PERCENT / FIXED 는 추가하지 않는다.
 *
 * <p>활성 fee 쿠폰은 모든 기존 유저에게 발급한다 (재시작 시 idempotent). 신규 가입자에게는 AuthService.completeSignup 에서 동일하게
 * 발급한다.
 */
@Component
@RequiredArgsConstructor
public class CouponInitializer {

  private final CouponRepository couponRepository;
  private final UserCouponRepository userCouponRepository;
  private final UserRepository userRepository;

  @PostConstruct
  @Transactional
  public void init() {
    if (couponRepository.count() == 0) {
      seedCatalog();
    }
    issueAllFeeCouponsToAllUsers();
  }

  private void seedCatalog() {
    LocalDateTime now = LocalDateTime.now();
    LocalDateTime farFuture = LocalDate.of(2026, 12, 31).atTime(LocalTime.MAX);

    couponRepository.saveAll(
        List.of(
            Coupon.builder()
                .couponCode("SIGNUP_FEE_05")
                .couponName("신규 가입 축하 (수수료 0.5% 할인)")
                .discountType(DiscountType.FEE_DISCOUNT)
                .discountValue(new BigDecimal("0.5"))
                .minOrderAmount(BigDecimal.ZERO)
                .validFrom(now)
                .validUntil(farFuture)
                .isActive(true)
                .build(),
            Coupon.builder()
                .couponCode("FEE_DISCOUNT_10")
                .couponName("수수료 1.0% 할인")
                .discountType(DiscountType.FEE_DISCOUNT)
                .discountValue(new BigDecimal("1.0"))
                .minOrderAmount(BigDecimal.ZERO)
                .validFrom(now)
                .validUntil(farFuture)
                .isActive(true)
                .build(),
            Coupon.builder()
                .couponCode("FEE_DISCOUNT_15")
                .couponName("수수료 1.5% 할인")
                .discountType(DiscountType.FEE_DISCOUNT)
                .discountValue(new BigDecimal("1.5"))
                .minOrderAmount(BigDecimal.ZERO)
                .validFrom(now)
                .validUntil(farFuture)
                .isActive(true)
                .build(),
            Coupon.builder()
                .couponCode("FEE_DISCOUNT_20")
                .couponName("수수료 2.0% 할인")
                .discountType(DiscountType.FEE_DISCOUNT)
                .discountValue(new BigDecimal("2.0"))
                .minOrderAmount(BigDecimal.ZERO)
                .validFrom(now)
                .validUntil(farFuture)
                .isActive(true)
                .build(),
            Coupon.builder()
                .couponCode("INVITE_FEE_10")
                .couponName("친구 추천 감사 쿠폰")
                .discountType(DiscountType.FEE_DISCOUNT)
                .discountValue(new BigDecimal("1.0"))
                .minOrderAmount(BigDecimal.ZERO)
                .validFrom(now)
                .validUntil(farFuture)
                .isActive(true)
                .build()));
  }

  private void issueAllFeeCouponsToAllUsers() {
    List<Coupon> activeFeeCoupons =
        couponRepository.findAll().stream()
            .filter(c -> Boolean.TRUE.equals(c.getIsActive()))
            .filter(c -> c.getDiscountType() == DiscountType.FEE_DISCOUNT)
            .filter(c -> c.getCouponCode() == null || !c.getCouponCode().startsWith("INVITE_"))
            .toList();
    if (activeFeeCoupons.isEmpty()) return;

    for (User user : userRepository.findAll()) {
      for (Coupon coupon : activeFeeCoupons) {
        if (!userCouponRepository.existsByUserIdAndCouponId(user.getId(), coupon.getId())) {
          userCouponRepository.save(
              UserCoupon.builder()
                  .user(user)
                  .coupon(coupon)
                  .validUntil(coupon.getValidUntil())
                  .build());
        }
      }
    }
  }
}
