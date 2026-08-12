package com.easyrent.backend.domain.v1.notification;

import com.easyrent.backend.domain.v1.notification.entity.Notification.NotificationType;
import com.easyrent.backend.domain.v1.notification.entity.NotificationTemplate;
import com.easyrent.backend.domain.v1.notification.repository.NotificationTemplateRepository;
import jakarta.annotation.PostConstruct;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 알림 템플릿 시드 초기화기.
 *
 * <p>코드(스케줄러 등)가 참조하는 templateCode와 DB의 실제 행을 정합시킨다. 동작 모델:
 *
 * <ul>
 *   <li>해당 templateCode 가 DB에 없으면 → 신규 INSERT (정상 동작 시작)
 *   <li>이미 존재하면 → <b>title/message는 보존</b>하되, 기술 메타데이터(notificationType, availableVariables)가 캐노니컬과
 *       다르면 WARN 로그만 남김 (운영 편집본 자동 덮어쓰기 금지)
 * </ul>
 *
 * <p>왜 단순 count() > 0 가드를 쓰지 않는가: 기존 운영 DB가 잘못된 템플릿 코드(예: COUPON_EXPIRE_SOON)만 갖고 있어, 코드가 조회하는
 * COUPON_EXPIRE_1DAY / PAYMENT_1DAY_BEFORE 가 부재한 상태에서 가드가 신규 시드를 차단해 모든 알림이 무력화돼 있었다. 부재 시드만 골라
 * 보강하면 운영 편집본을 건드리지 않고도 누락된 알림을 복구할 수 있다.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationInitializer {

  private final NotificationTemplateRepository notificationTemplateRepository;

  @PostConstruct
  @Transactional
  public void init() {
    for (NotificationTemplate canonical : canonicalSeeds()) {
      Optional<NotificationTemplate> existing =
          notificationTemplateRepository.findByTemplateCode(canonical.getTemplateCode());

      if (existing.isEmpty()) {
        notificationTemplateRepository.save(canonical);
        log.info("📥 알림 템플릿 신규 시드: {}", canonical.getTemplateCode());
        continue;
      }

      NotificationTemplate row = existing.get();
      boolean typeDrift = row.getNotificationType() != canonical.getNotificationType();
      boolean varsDrift =
          !java.util.Objects.equals(row.getAvailableVariables(), canonical.getAvailableVariables());

      if (typeDrift || varsDrift) {
        // 운영자가 admin UI에서 title/message를 수정했을 가능성이 있어 자동 덮어쓰기는 하지 않는다.
        // 다만 기술 메타데이터 불일치는 호출부와의 계약 위반이므로 운영팀이 인지하도록 경고만 남긴다.
        log.warn(
            "⚠️ 알림 템플릿 메타데이터 drift 감지 — code={}, typeMismatch={}, variablesMismatch={}"
                + " (수동 정정 또는 별도 마이그레이션 필요)",
            canonical.getTemplateCode(),
            typeDrift,
            varsDrift);
      }
    }
  }

  /**
   * 코드(스케줄러)가 참조하는 templateCode와 1:1로 매칭되는 캐노니컬 시드 정의.
   *
   * <p>변수 스키마는 호출부가 채워주는 키와 일치해야 한다.
   *
   * <ul>
   *   <li>PAYMENT_3DAYS_BEFORE / PAYMENT_1DAY_BEFORE — {@link
   *       com.easyrent.backend.domain.v1.notification.scheduler.PaymentNotificationScheduler} address
   *       / amount / paymentDate 전달
   *   <li>COUPON_EXPIRE_1DAY — {@link
   *       com.easyrent.backend.domain.v1.notification.scheduler.CouponNotificationScheduler}
   *       couponName / expireDate 전달
   *   <li>PAYMENT_COMPLETE — 보존용 (현재 코드 경로는 NotificationService.sendPaymentSuccessNotification 가
   *       문자열을 직접 조립하지만, 향후 템플릿 기반으로 전환할 수 있도록 시드 유지)
   * </ul>
   */
  private List<NotificationTemplate> canonicalSeeds() {
    return List.of(
        NotificationTemplate.builder()
            .templateCode("PAYMENT_3DAYS_BEFORE")
            .templateName("월세 결제 3일 전 알림")
            .notificationType(NotificationType.PAYMENT_UPCOMING)
            .title("월세 결제일이 3일 남았어요")
            .message("{address} {amount}원 결제일이 {paymentDate} 입니다. 미리 카드를 확인해주세요.")
            .availableVariables(
                "{\"address\": \"주소\", \"amount\": \"결제 금액\", \"paymentDate\": \"결제일\"}")
            .isActive(true)
            .description("결제일 3일 전에 발송")
            .scheduleCron("0 0 9 * * *")
            .build(),
        NotificationTemplate.builder()
            .templateCode("PAYMENT_1DAY_BEFORE")
            .templateName("월세 결제 1일 전 알림")
            .notificationType(NotificationType.PAYMENT_UPCOMING)
            .title("내일이 월세 결제일이에요")
            .message("{address} {amount}원이 내일({paymentDate}) 결제됩니다. 카드 잔액을 확인해주세요.")
            .availableVariables(
                "{\"address\": \"주소\", \"amount\": \"결제 금액\", \"paymentDate\": \"결제일\"}")
            .isActive(true)
            .description("결제일 1일 전에 발송 (매일 오전 9시)")
            .scheduleCron("0 0 9 * * *")
            .build(),
        NotificationTemplate.builder()
            .templateCode("PAYMENT_3DAYS_BEFORE_ONE_TIME")
            .templateName("일회성 결제 3일 전 확인 알림")
            .notificationType(NotificationType.PAYMENT_UPCOMING)
            .title("월세 납부일이 다가와요")
            .message(
                "{address} 월세 납부일이 {paymentDate} 입니다. 작성하신 송금 정보(임대인 계좌·금액 {amount}원)를 다시 한 번 확인해주세요.")
            .availableVariables(
                "{\"address\": \"주소\", \"amount\": \"결제 금액\", \"paymentDate\": \"결제일\"}")
            .isActive(true)
            .description("일회성 결제 계약 3일 전 — 자동이체가 아니므로 사용자가 직접 송금 정보를 확인하도록 안내")
            .scheduleCron("0 0 9 * * *")
            .build(),
        NotificationTemplate.builder()
            .templateCode("COUPON_EXPIRE_1DAY")
            .templateName("쿠폰 만료 1일 전 알림")
            .notificationType(NotificationType.COUPON_EXPIRE)
            .title("보유하신 쿠폰이 곧 만료돼요")
            .message("{couponName} 쿠폰이 {expireDate}에 만료됩니다. 만료 전 사용해주세요.")
            .availableVariables("{\"couponName\": \"쿠폰 이름\", \"expireDate\": \"만료일\"}")
            .isActive(true)
            .description("쿠폰 만료 1일 전 발송")
            .scheduleCron("0 0 10 * * *")
            .build(),
        NotificationTemplate.builder()
            .templateCode("PAYMENT_COMPLETE")
            .templateName("월세 결제 완료 알림")
            .notificationType(NotificationType.PAYMENT_COMPLETE)
            .title("월세 결제가 완료되었습니다")
            .message("{amount}원이 정상적으로 결제되었습니다. ({paymentDate})")
            .availableVariables("{\"amount\": \"결제 금액\", \"paymentDate\": \"결제일\"}")
            .isActive(true)
            .description("결제 성공 시 발송 (현재는 NotificationService 직접 조립, 향후 전환용 시드)")
            .build());
  }
}
