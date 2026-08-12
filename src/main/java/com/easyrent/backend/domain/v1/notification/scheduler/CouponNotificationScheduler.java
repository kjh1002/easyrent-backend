package com.easyrent.backend.domain.v1.notification.scheduler;

import com.easyrent.backend.domain.v1.coupon.entity.Coupon;
import com.easyrent.backend.domain.v1.coupon.entity.UserCoupon;
import com.easyrent.backend.domain.v1.coupon.repository.UserCouponRepository;
import com.easyrent.backend.domain.v1.notification.dto.BatchNotificationRequest;
import com.easyrent.backend.domain.v1.notification.dto.NotificationMessage;
import com.easyrent.backend.domain.v1.notification.service.NotificationService;
import com.easyrent.backend.domain.v1.notification.service.NotificationTemplateService;
import com.easyrent.backend.domain.v1.user.entity.User;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/** 쿠폰 만료 알림 스케줄러 */
@Component
@RequiredArgsConstructor
@Slf4j
public class CouponNotificationScheduler {

  private final UserCouponRepository userCouponRepository;
  private final NotificationService notificationService;
  private final NotificationTemplateService templateService;

  /**
   * 쿠폰 만료 1일 전 알림.
   *
   * <p>해당 쿠폰을 실제로 발급받은(UserCoupon ISSUED) 사용자에게만 전송한다. JOIN FETCH로 user/coupon을 한 번의 쿼리로 로드하여 N+1을
   * 방지하고, 모든 알림을 배치로 모아 단일 트랜잭션 + 단일 FCM sendEach 호출로 처리한다.
   */
  public void sendCouponExpireNotification() {
    LocalDateTime tomorrow = LocalDateTime.now().plusDays(1);
    LocalDateTime tomorrowEnd = tomorrow.plusDays(1);

    List<UserCoupon> userCoupons =
        userCouponRepository.findExpiringIssuedWithUserAndCoupon(tomorrow, tomorrowEnd);

    List<BatchNotificationRequest> batch = new ArrayList<>(userCoupons.size());
    for (UserCoupon uc : userCoupons) {
      User user = uc.getUser();
      Coupon coupon = uc.getCoupon();

      // 사전 필터링: DB INSERT 자체를 절약
      if (!user.getNotificationCouponExpire()) {
        continue;
      }

      try {
        LocalDateTime expireAt =
            uc.getValidUntil() != null ? uc.getValidUntil() : coupon.getValidUntil();
        Map<String, String> variables = new HashMap<>();
        variables.put("couponName", coupon.getCouponName());
        variables.put("expireDate", expireAt.toLocalDate().toString());

        NotificationMessage message =
            templateService.createMessage("COUPON_EXPIRE_1DAY", variables);

        batch.add(
            new BatchNotificationRequest(
                user,
                message.getType(),
                message.getTitle(),
                message.getMessage(),
                coupon.getId(),
                "COUPON"));
      } catch (Exception e) {
        log.error("❌ 쿠폰 만료 알림 준비 실패 (UserCoupon ID: {}): {}", uc.getId(), e.getMessage());
      }
    }

    notificationService.createAndSendBatchNotifications(batch);

    log.info("✅ 쿠폰 만료 알림 배치 등록 완료: {} 건 (대상 UserCoupon: {}개)", batch.size(), userCoupons.size());
  }
}
