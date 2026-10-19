package com.easyrent.backend.domain.v1.user.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.notification.entity.Notification.NotificationType;
import com.easyrent.backend.domain.v1.notification.service.NotificationService;
import com.easyrent.backend.domain.v1.terms.entity.TermsAgreement;
import com.easyrent.backend.domain.v1.terms.entity.TermsUser;
import com.easyrent.backend.domain.v1.terms.repository.TermsAgreementRepository;
import com.easyrent.backend.domain.v1.terms.repository.TermsUserRepository;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class MarketingConsentServiceTest {

  private final UserRepository users = mock(UserRepository.class);
  private final TermsAgreementRepository terms = mock(TermsAgreementRepository.class);
  private final TermsUserRepository termsUsers = mock(TermsUserRepository.class);
  private final NotificationService notifications = mock(NotificationService.class);
  private final MarketingConsentService service =
      new MarketingConsentService(users, terms, termsUsers, notifications);

  @Test
  void withdrawTurnsOffAdSubItemsRecordsHistoryAndNotifies() {
    User user = User.builder().build();
    user.setNotificationMarketing(true);
    user.setNotificationCouponExpire(true);
    user.setNotificationEvent(true);
    user.setMarketingAgreedAt(LocalDateTime.now().minusDays(1));
    when(terms.findByCodeAndIsActiveTrue("MARKETING"))
        .thenReturn(Optional.of(TermsAgreement.builder().code("MARKETING").build()));

    service.change(user, false);

    assertFalse(user.getNotificationMarketing());
    assertFalse(user.getNotificationCouponExpire());
    assertFalse(user.getNotificationEvent());
    assertNull(user.getMarketingAgreedAt());
    verify(termsUsers).save(any(TermsUser.class));
    verify(notifications)
        .createAndSendNotification(
            eq(user),
            eq(NotificationType.MARKETING_CONSENT),
            anyString(),
            anyString(),
            any(),
            any());
  }

  @Test
  void agreeSetsAgreedAtWithoutTouchingSubItems() {
    User user = User.builder().build();
    when(terms.findByCodeAndIsActiveTrue("MARKETING")).thenReturn(Optional.empty());

    service.change(user, true);

    assertTrue(user.getNotificationMarketing());
    assertNotNull(user.getMarketingAgreedAt());
    assertFalse(user.getNotificationCouponExpire()); // 기본 꺼짐 유지, 사용자가 직접 켜야 함
  }

  @Test
  void reconfirmNoticeMarksSentAt() {
    User user = User.builder().build();
    user.setNotificationMarketing(true);
    user.setMarketingAgreedAt(LocalDateTime.now().minusYears(2).minusDays(1));
    when(users.findMarketingReconfirmCandidates(any())).thenReturn(List.of(user));

    assertEquals(1, service.sendReconfirmNotices());
    assertNotNull(user.getMarketingReconfirmNoticeSentAt());
  }
}
