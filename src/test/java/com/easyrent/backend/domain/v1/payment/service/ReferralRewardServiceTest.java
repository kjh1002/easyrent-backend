package com.easyrent.backend.domain.v1.payment.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.coupon.entity.Coupon;
import com.easyrent.backend.domain.v1.coupon.entity.UserCoupon;
import com.easyrent.backend.domain.v1.coupon.repository.CouponRepository;
import com.easyrent.backend.domain.v1.coupon.repository.UserCouponRepository;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.point.entity.Point.PointType;
import com.easyrent.backend.domain.v1.point.service.PointService;
import com.easyrent.backend.domain.v1.user.entity.BenefitGrant;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.BenefitGrantRepository;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.domain.v1.user.service.PhoneHmacService;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Disabled;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
// [혜택 종료 2026-10] 친구 초대 보상 지급이 중단되어(TransferService·AdminPaymentService 호출 제거) 서비스 자체는 더 이상 실행되지
// 않는다.
// 복구 시 다시 켠다.
@Disabled("친구 초대 보상 종료(2026-10) — 서비스 미호출")
class ReferralRewardServiceTest {

  private final UserRepository users = mock(UserRepository.class);
  private final CouponRepository coupons = mock(CouponRepository.class);
  private final UserCouponRepository userCoupons = mock(UserCouponRepository.class);
  private final PointService points = mock(PointService.class);
  private final PhoneHmacService hmac = mock(PhoneHmacService.class);
  private final BenefitGrantRepository grants = mock(BenefitGrantRepository.class);
  private final ReferralRewardService service =
      new ReferralRewardService(users, coupons, userCoupons, points, hmac, grants);

  private final Payment payment = mock(Payment.class);
  private final User invitee = mock(User.class);

  @BeforeEach
  void setUp() {
    when(payment.getId()).thenReturn(100L);
    when(payment.getUser()).thenReturn(invitee);
    when(invitee.getId()).thenReturn(2L);
    when(users.findByIdForUpdate(2L)).thenReturn(Optional.of(invitee));
    when(invitee.getPhone()).thenReturn("01012345678");
    when(hmac.hmac("01012345678")).thenReturn("h");
    User referrer = mock(User.class);
    when(referrer.getId()).thenReturn(1L);
    when(users.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(referrer));
    Coupon invite = Coupon.builder().couponCode("INVITE_FEE_10").isActive(true).build();
    when(coupons.findByCouponCode("INVITE_FEE_10")).thenReturn(Optional.of(invite));
  }

  @Test
  void firstTransferOfReferredUserGrantsBothRewards() {
    when(invitee.getReferredBy()).thenReturn(1L);

    service.grantOnFirstTransfer(payment);

    verify(points).addPoints(1L, 2000, PointType.EARN, "친구 초대 보상");
    verify(userCoupons).save(any(UserCoupon.class));
    verify(invitee).setReferralRewardedAt(any());
    verify(grants).save(any(BenefitGrant.class));
  }

  @Test
  void samePhoneAlreadyRewardedGrantsNothing() {
    // 같은 사람(번호)을 새 계정으로 다시 초대한 경우
    when(invitee.getReferredBy()).thenReturn(1L);
    when(grants.existsByPhoneHmacAndBenefitType("h", BenefitGrant.BenefitType.REFERRAL))
        .thenReturn(true);

    service.grantOnFirstTransfer(payment);

    verify(points, never()).addPoints(anyLong(), anyInt(), any(), any());
    verify(userCoupons, never()).save(any());
  }

  @Test
  void alreadyRewardedGrantsNothing() {
    when(invitee.getReferredBy()).thenReturn(1L);
    when(invitee.getReferralRewardedAt()).thenReturn(LocalDateTime.now());

    service.grantOnFirstTransfer(payment);

    verify(points, never()).addPoints(anyLong(), anyInt(), any(), any());
    verify(userCoupons, never()).save(any());
  }

  @Test
  void notReferredGrantsNothing() {
    when(invitee.getReferredBy()).thenReturn(null);

    service.grantOnFirstTransfer(payment);

    verify(points, never()).addPoints(anyLong(), anyInt(), any(), any());
    verify(userCoupons, never()).save(any());
  }
}
