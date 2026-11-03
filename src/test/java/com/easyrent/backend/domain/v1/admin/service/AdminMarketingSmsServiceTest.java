package com.easyrent.backend.domain.v1.admin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.admin.dto.MarketingSmsRequest;
import com.easyrent.backend.domain.v1.notification.sms.MarketingSmsSender;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class AdminMarketingSmsServiceTest {

  @Test
  void quietHoursAre21To8() {
    assertTrue(AdminMarketingSmsService.isQuietHours(LocalTime.of(21, 0)));
    assertTrue(AdminMarketingSmsService.isQuietHours(LocalTime.of(0, 0)));
    assertTrue(AdminMarketingSmsService.isQuietHours(LocalTime.of(7, 59, 59)));
    assertFalse(AdminMarketingSmsService.isQuietHours(LocalTime.of(8, 0)));
    assertFalse(AdminMarketingSmsService.isQuietHours(LocalTime.of(20, 59, 59)));
  }

  @Test
  void targetMustBeExplicit() {
    UserRepository users = mock(UserRepository.class);
    MarketingSmsSender sender = mock(MarketingSmsSender.class);
    when(sender.isConfigured()).thenReturn(true);
    when(users.findMarketingSmsPhones()).thenReturn(List.of("01011112222", "01033334444"));
    when(users.findMarketingSmsPhonesByMemberCodeIn(List.of("Ku1zJG")))
        .thenReturn(List.of("01011112222"));
    AdminMarketingSmsService service =
        new AdminMarketingSmsService(users, sender, mock(AdminLogService.class));

    MarketingSmsRequest noTarget = new MarketingSmsRequest();
    noTarget.setMessage("본문");
    assertThatThrownBy(() -> service.preview(noTarget))
        .isInstanceOf(CustomException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.INVALID_INPUT);

    MarketingSmsRequest both = new MarketingSmsRequest();
    both.setMessage("본문");
    both.setSendToAll(true);
    both.setTargetMemberCodes(List.of("Ku1zJG"));
    assertThatThrownBy(() -> service.preview(both)).isInstanceOf(CustomException.class);

    MarketingSmsRequest all = new MarketingSmsRequest();
    all.setMessage("본문");
    all.setSendToAll(true);
    assertThat(service.preview(all).targetCount()).isEqualTo(2);

    MarketingSmsRequest selected = new MarketingSmsRequest();
    selected.setMessage("본문");
    selected.setTargetMemberCodes(List.of("Ku1zJG"));
    assertThat(service.preview(selected).targetCount()).isEqualTo(1);
  }
}
