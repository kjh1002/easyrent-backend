package com.easyrent.backend.domain.v1.user.service;

import com.easyrent.backend.domain.v1.notification.entity.Notification.NotificationType;
import com.easyrent.backend.domain.v1.notification.service.NotificationService;
import com.easyrent.backend.domain.v1.terms.entity.TermsUser;
import com.easyrent.backend.domain.v1.terms.repository.TermsAgreementRepository;
import com.easyrent.backend.domain.v1.terms.repository.TermsUserRepository;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 광고성 정보 수신 동의 (정보통신망법 제50조).
 *
 * <ul>
 *   <li>동의·철회 시 약관 동의 이력(TermsUser) 기록 + 처리 결과 통지 (14일 내 통지 의무)
 *   <li>동의일로부터 2년마다 수신 동의 여부 재확인 안내
 *   <li>쿠폰 만료·이벤트 알림은 동의가 있어야만 켜짐 — 철회 시 함께 끔
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MarketingConsentService {

  public static final String TERMS_CODE = "MARKETING";
  private static final int RECONFIRM_YEARS = 2;

  private final UserRepository userRepository;
  private final TermsAgreementRepository termsAgreementRepository;
  private final TermsUserRepository termsUserRepository;
  private final NotificationService notificationService;

  /** 동의 상태를 사용자 알림 설정에 반영. 가입·설정 변경 공통. */
  public static void apply(User user, boolean agreed, LocalDateTime at) {
    user.setNotificationMarketing(agreed);
    user.setMarketingAgreedAt(agreed ? at : null);
    user.setMarketingReconfirmNoticeSentAt(null);
    if (!agreed) {
      user.setNotificationCouponExpire(false);
      user.setNotificationEvent(false);
    }
  }

  /** 알림 설정에서 동의·철회: 반영 + 이력 기록 + 처리 결과 통지. */
  @Transactional
  public void change(User user, boolean agreed) {
    LocalDateTime now = LocalDateTime.now();
    apply(user, agreed, now);
    termsAgreementRepository
        .findByCodeAndIsActiveTrue(TERMS_CODE)
        .ifPresent(
            terms ->
                termsUserRepository.save(
                    TermsUser.builder()
                        .user(user)
                        .termsAgreement(terms)
                        .agreedAt(now)
                        .agree(agreed)
                        .build()));
    String date = now.toLocalDate().toString();
    notificationService.createAndSendNotification(
        user,
        NotificationType.MARKETING_CONSENT,
        agreed ? "광고성 정보 수신에 동의했어요" : "광고성 정보 수신 동의를 철회했어요",
        agreed
            ? "처리 일시 " + date + ". 쿠폰·이벤트 등 혜택 소식을 보내드려요. 알림 설정에서 언제든 철회할 수 있어요."
            : "처리 일시 " + date + ". 더 이상 광고성 정보를 보내지 않아요.",
        user.getId(),
        "USER");
  }

  /** 2년 주기 재확인 안내. 멱등: 안내 후 2년 동안 다시 보내지 않음. */
  @Transactional
  public int sendReconfirmNotices() {
    LocalDateTime now = LocalDateTime.now();
    List<User> targets =
        userRepository.findMarketingReconfirmCandidates(now.minusYears(RECONFIRM_YEARS));
    int sent = 0;
    for (User u : targets) {
      try {
        notificationService.createAndSendNotification(
            u,
            NotificationType.MARKETING_CONSENT,
            "광고성 정보 수신 동의를 유지할까요?",
            "동의일 "
                + u.getMarketingAgreedAt().toLocalDate()
                + "부터 광고성 정보를 받고 계세요. 계속 받으시려면 그대로 두시고, 원치 않으시면 알림 설정에서 해제해주세요.",
            u.getId(),
            "USER");
        u.setMarketingReconfirmNoticeSentAt(now);
        sent++;
      } catch (Exception e) {
        log.warn("[MarketingConsent] 재확인 안내 발송 실패 userId={}: {}", u.getId(), e.getMessage());
      }
    }
    log.info("[MarketingConsent] 2년 재확인 안내 발송 {}건", sent);
    return sent;
  }
}
