package com.easyrent.backend.global.alert;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

@Tag("unit")
class AlertNotifierDiscordTest {

  @Test
  @DisplayName("Discord embed 형식으로 만들고 멘션을 막으며, 채널 웹훅이 없으면 시스템 채널로 보낸다")
  void discordPayloadAndRouting() throws Exception {
    AlertNotifier notifier = new AlertNotifier(new AlertThrottle());
    ReflectionTestUtils.setField(notifier, "nodeName", "be1");
    ReflectionTestUtils.setField(notifier, "systemWebhook", "https://discord.test/system");
    ReflectionTestUtils.setField(notifier, "paymentWebhook", "https://discord.test/payment");
    ReflectionTestUtils.setField(notifier, "contractWebhook", "");

    JsonNode root =
        new ObjectMapper()
            .readTree(
                notifier.buildPayload(
                    AlertLevel.CRITICAL, "결제 승인 실패", "@everyone 상세", Map.of("paymentId", "17")));
    JsonNode embed = root.get("embeds").get(0);
    assertThat(embed.get("title").asText()).isEqualTo("🔴 결제 승인 실패");
    assertThat(embed.get("color").asInt()).isEqualTo(0xe01e5a);
    assertThat(embed.get("description").asText()).startsWith("```").contains("@everyone 상세");
    assertThat(embed.get("fields").toString()).contains("be1").contains("paymentId").contains("17");
    assertThat(root.get("allowed_mentions").get("parse").size()).isZero();

    assertThat(
            (String) ReflectionTestUtils.invokeMethod(notifier, "webhookFor", AlertChannel.PAYMENT))
        .isEqualTo("https://discord.test/payment");
    assertThat(
            (String)
                ReflectionTestUtils.invokeMethod(notifier, "webhookFor", AlertChannel.CONTRACT))
        .isEqualTo("https://discord.test/system");
  }
}
