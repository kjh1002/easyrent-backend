package com.easyrent.backend.domain.v1.admin.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalTime;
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
}
