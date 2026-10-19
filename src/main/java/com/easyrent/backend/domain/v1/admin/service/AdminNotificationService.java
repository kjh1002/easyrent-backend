package com.easyrent.backend.domain.v1.admin.service;

import com.easyrent.backend.domain.v1.admin.dto.BroadcastNotificationRequest;
import com.easyrent.backend.domain.v1.notification.entity.Notification.NotificationType;
import com.easyrent.backend.domain.v1.notification.service.NotificationService;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 관리자 알림 서비스 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AdminNotificationService {

  private final UserRepository userRepository;
  private final NotificationService notificationService;

  /**
   * 알림 일괄 전송
   *
   * @param request 알림 전송 요청
   */
  @Transactional
  public void broadcastNotification(BroadcastNotificationRequest request) {
    // 대상 사용자 조회
    List<User> users =
        request.getTargetUserIds() == null
            ? userRepository.findAll()
            : userRepository.findAllById(request.getTargetUserIds());

    int sentCount = 0;
    for (User user : users) {
      // 알림 설정 확인
      if (!checkNotificationSetting(user, request.getType())) {
        continue;
      }

      // 템플릿 변수 치환
      String message =
          replaceTemplateVariables(request.getMessage(), user, request.getTemplateVariables());

      notificationService.createAndSendNotification(
          user, request.getType(), request.getTitle(), message, null, null);

      sentCount++;
    }

    log.info("✅ 관리자 알림 전송 완료: {} 건 (대상: {}명)", sentCount, users.size());
  }

  /**
   * 사용자 알림 설정 확인
   *
   * @param user 사용자
   * @param type 알림 타입
   * @return 알림 수신 가능 여부
   */
  private boolean checkNotificationSetting(User user, NotificationType type) {
    return switch (type) {
      case PAYMENT_UPCOMING ->
          user.getNotificationPayment3days() || user.getNotificationPayment1day();
      case PAYMENT_COMPLETE -> user.getNotificationPaymentComplete();
      case PAYMENT_FAIL -> user.getNotificationPaymentFail();
      case PAYMENT_CHANGE -> user.getNotificationPaymentChange();
        // 쿠폰 만료·이벤트는 광고성 정보 — 광고성 수신 동의가 있어야만 발송
      case COUPON_EXPIRE -> user.getNotificationMarketing() && user.getNotificationCouponExpire();
      case EVENT -> user.getNotificationMarketing() && user.getNotificationEvent();
      case ANNOUNCEMENT -> user.getNotificationAnnouncement();
      case MARKETING -> user.getNotificationMarketing();
      case CONTRACT_REVIEW -> true;
      case DORMANCY -> true;
      case MARKETING_CONSENT -> true;
    };
  }

  /**
   * 템플릿 변수 치환
   *
   * @param template 템플릿 문자열
   * @param user 사용자
   * @param variables 커스텀 변수
   * @return 치환된 문자열
   */
  private String replaceTemplateVariables(
      String template, User user, Map<String, String> variables) {

    String result = template;

    // 기본 변수 치환
    result = result.replace("{name}", user.getName());
    result = result.replace("{email}", user.getEmail());
    result = result.replace("{phone}", user.getPhone());

    // 커스텀 변수 치환
    if (variables != null) {
      for (Map.Entry<String, String> entry : variables.entrySet()) {
        result = result.replace("{" + entry.getKey() + "}", entry.getValue());
      }
    }

    return result;
  }
}
