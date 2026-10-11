package com.easyrent.backend.domain.v1.payment.service;

import com.easyrent.backend.domain.v1.coupon.entity.UserCoupon;
import com.easyrent.backend.domain.v1.coupon.repository.CouponRepository;
import com.easyrent.backend.domain.v1.coupon.repository.UserCouponRepository;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.point.entity.Point.PointType;
import com.easyrent.backend.domain.v1.point.service.PointService;
import com.easyrent.backend.domain.v1.user.entity.BenefitGrant;
import com.easyrent.backend.domain.v1.user.entity.BenefitGrant.BenefitType;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.BenefitGrantRepository;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.domain.v1.user.service.PhoneHmacService;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 친구 초대 보상 — 가입 즉시가 아니라 초대받은 친구의 첫 결제가 송금 완료된 시점에 지급한다.
 *
 * <p>가입만으로 주면 추천인 코드로 가짜 가입을 반복해 포인트를 모을 수 있고, 결제 승인 시점에 주면 결제→취소 반복으로 같은 문제가 생긴다. 송금 완료는 취소가 불가능한
 * 시점이라 여기서 지급한다. 1회 보장은 초대받은 친구 row 를 잠그고 referralRewardedAt 표식으로 한다 — 관리자 수동 완료와 빅스 웹훅이 동시에 들어와도 한
 * 번만 지급된다.
 */
@Service
@RequiredArgsConstructor
public class ReferralRewardService {

  static final int REFERRER_POINTS = 2000;
  static final String INVITEE_COUPON_CODE = "INVITE_FEE_10";

  private final UserRepository userRepository;
  private final CouponRepository couponRepository;
  private final UserCouponRepository userCouponRepository;
  private final PointService pointService;
  private final PhoneHmacService phoneHmacService;
  private final BenefitGrantRepository benefitGrantRepository;

  /** 송금 완료 처리 직후 호출 (같은 트랜잭션). */
  public void grantOnFirstTransfer(Payment payment) {
    if (payment.getUser().getReferredBy() == null) {
      return;
    }
    User invitee = userRepository.findByIdForUpdate(payment.getUser().getId()).orElse(null);
    if (invitee == null || invitee.getReferralRewardedAt() != null) {
      return;
    }
    Long referrerId = invitee.getReferredBy();
    invitee.setReferralRewardedAt(LocalDateTime.now());
    userRepository.save(invitee);
    // 같은 사람(번호)을 새 계정으로 다시 초대해 보상을 반복 수령하지 못하게 번호당 1회 (benefit_grants UNIQUE)
    if (invitee.getPhone() == null) {
      return;
    }
    String phoneHmac = phoneHmacService.hmac(invitee.getPhone());
    if (benefitGrantRepository.existsByPhoneHmacAndBenefitType(phoneHmac, BenefitType.REFERRAL)) {
      return;
    }
    benefitGrantRepository.save(new BenefitGrant(phoneHmac, BenefitType.REFERRAL, invitee.getId()));

    userRepository
        .findByIdAndDeletedFalse(referrerId)
        .ifPresent(
            referrer ->
                pointService.addPoints(
                    referrer.getId(), REFERRER_POINTS, PointType.EARN, "친구 초대 보상"));

    couponRepository
        .findByCouponCode(INVITEE_COUPON_CODE)
        .filter(c -> Boolean.TRUE.equals(c.getIsActive()))
        .filter(c -> !userCouponRepository.existsByUserIdAndCouponId(invitee.getId(), c.getId()))
        .ifPresent(
            c ->
                userCouponRepository.save(
                    UserCoupon.builder()
                        .user(invitee)
                        .coupon(c)
                        .validUntil(c.getValidUntil())
                        .build()));
  }
}
