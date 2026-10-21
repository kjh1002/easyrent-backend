package com.easyrent.backend.domain.v1.coupon;

import com.easyrent.backend.domain.v1.coupon.entity.Coupon;
import com.easyrent.backend.domain.v1.coupon.entity.Coupon.DiscountType;
import com.easyrent.backend.domain.v1.coupon.entity.UserCoupon;
import com.easyrent.backend.domain.v1.coupon.repository.CouponRepository;
import com.easyrent.backend.domain.v1.coupon.repository.UserCouponRepository;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import jakarta.annotation.PostConstruct;
import java.math.BigDecimal;
import java.time.LocalDateTime;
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
 * 발급한다. 단 SIGNUP_ 쿠폰(신규 가입 첫 결제용)은 기존 유저 일괄 발급에서 제외하고 가입 시에만 발급한다.
 */
@Component
@RequiredArgsConstructor
public class CouponInitializer {

  public static final String SIGNUP_COUPON_CODE = "SIGNUP_FEE_29";

  private final CouponRepository couponRepository;
  private final UserCouponRepository userCouponRepository;
  private final UserRepository userRepository;

  @PostConstruct
  @Transactional
  public void init() {
    if (couponRepository.count() == 0) {
      seedCatalog();
    }
    // 기존 DB도 폐지된 쿠폰을 다시 발급하지 않도록 정리한다. 결제 참조/사용 이력은 보존한다.
    // SIGNUP_FEE_05 는 기본 수수료 2.9% 전환 때 SIGNUP_FEE_29(첫 결제 수수료 면제)로 대체됐다.
    deactivate("FEE_DISCOUNT_20");
    // 0.5%/1.0%/1.5% 쿠폰은 테스트 데이터(수수료·혜택 정책 2026-10-04) — 운영 대상 아님.
    deactivate("SIGNUP_FEE_05");
    deactivate("FEE_DISCOUNT_10");
    deactivate("FEE_DISCOUNT_15");
    // 초대 쿠폰도 유효기간 없음 — 기존 DB 의 고정 만료일(2026-12-31)을 해제한다.
    couponRepository
        .findByCouponCode("INVITE_FEE_10")
        .filter(coupon -> coupon.getValidUntil() != null)
        .ifPresent(
            coupon -> {
              coupon.setValidUntil(null);
              couponRepository.save(coupon);
            });
    // [혜택 종료 2026-10] 신규 가입 첫 결제 쿠폰·친구 초대 쿠폰 비활성화. 이미 발급된 분도 목록·결제에서 제외된다(coupon.isActive 검사).
    deactivate(SIGNUP_COUPON_CODE);
    deactivate("INVITE_FEE_10");
    userCouponRepository.clearValidUntilForCoupons(List.of("INVITE_FEE_10", SIGNUP_COUPON_CODE));
    // if (couponRepository.findByCouponCode(SIGNUP_COUPON_CODE).isEmpty()) {
    //   couponRepository.save(signupCoupon());
    // }
    issueAllFeeCouponsToAllUsers();
  }

  private void deactivate(String couponCode) {
    couponRepository
        .findByCouponCode(couponCode)
        .filter(coupon -> Boolean.TRUE.equals(coupon.getIsActive()))
        .ifPresent(
            coupon -> {
              coupon.setIsActive(false);
              couponRepository.save(coupon);
            });
  }

  /**
   * 신규 가입 쿠폰 — 수수료율 2.9%p 인하. 일반정산 0%, 선정산 1.0%. 첫 결제 1회만(PaymentService.prepare 에서 검사), 유효기간 없음.
   */
  private Coupon signupCoupon() {
    return Coupon.builder()
        .couponCode(SIGNUP_COUPON_CODE)
        .couponName("신규 가입 축하 (첫 결제 수수료 0원)")
        .discountType(DiscountType.FEE_DISCOUNT)
        .discountValue(new BigDecimal("2.9"))
        .minOrderAmount(BigDecimal.ZERO)
        .validFrom(LocalDateTime.now())
        .isActive(true)
        .build();
  }

  private void seedCatalog() {
    LocalDateTime now = LocalDateTime.now();

    couponRepository.saveAll(
        List.of(
            Coupon.builder()
                .couponCode("INVITE_FEE_10")
                .couponName("친구 추천 감사 쿠폰")
                .discountType(DiscountType.FEE_DISCOUNT)
                .discountValue(new BigDecimal("1.0"))
                .minOrderAmount(BigDecimal.ZERO)
                .validFrom(now)
                .isActive(true)
                .build()));
  }

  private void issueAllFeeCouponsToAllUsers() {
    List<Coupon> activeFeeCoupons =
        couponRepository.findAll().stream()
            .filter(c -> Boolean.TRUE.equals(c.getIsActive()))
            .filter(c -> c.getDiscountType() == DiscountType.FEE_DISCOUNT)
            .filter(c -> c.getCouponCode() == null || !c.getCouponCode().startsWith("INVITE_"))
            .filter(c -> c.getCouponCode() == null || !c.getCouponCode().startsWith("SIGNUP_"))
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
