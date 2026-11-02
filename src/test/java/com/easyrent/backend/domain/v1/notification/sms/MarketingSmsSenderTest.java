package com.easyrent.backend.domain.v1.notification.sms;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class MarketingSmsSenderTest {

  @Test
  void textAlwaysCarriesAdPrefixAndOptOutNumber() {
    assertEquals(
        "(광고)이지렌트\n이번 달 혜택 안내\n\n무료수신거부 080-500-4233",
        MarketingSmsSender.buildText("  이번 달 혜택 안내 \n", "080-500-4233"));
  }
}
