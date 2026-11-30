package com.easyrent.backend.global.alert;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.UnknownHostException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

@Tag("unit")
class StartupFailureAlertTest {

  @Test
  @DisplayName("기동 실패 알림은 가장 안쪽 원인과 노드를 담고 멘션을 막는다")
  void payloadCarriesRootCauseAndNode() throws Exception {
    Exception failure =
        new IllegalStateException(
            "context failed", new RuntimeException(new UnknownHostException("vault.example")));

    JsonNode root = new ObjectMapper().readTree(StartupFailureAlert.payload("be1", failure));
    JsonNode embed = root.get("embeds").get(0);

    assertThat(embed.get("title").asText()).contains("서버 기동 실패");
    assertThat(embed.get("description").asText())
        .contains("UnknownHostException: vault.example")
        .doesNotContain("context failed");
    assertThat(embed.get("fields").get(0).get("value").asText()).isEqualTo("be1");
    assertThat(root.get("allowed_mentions").get("parse").size()).isZero();
  }

  @Test
  @DisplayName("같은 서버의 반복 실패는 30분 안에는 다시 알리지 않는다")
  void quietWindow(@TempDir Path dir) throws Exception {
    Path marker = dir.resolve(".startup-failure-alert");
    Instant now = Instant.parse("2026-11-30T03:00:00Z");

    assertThat(StartupFailureAlert.shouldSend(marker, now)).isTrue();

    Files.writeString(marker, "x");
    Files.setLastModifiedTime(marker, FileTime.from(now.minusSeconds(60)));
    assertThat(StartupFailureAlert.shouldSend(marker, now)).isFalse();

    Files.setLastModifiedTime(
        marker, FileTime.from(now.minus(StartupFailureAlert.QUIET).minusSeconds(1)));
    assertThat(StartupFailureAlert.shouldSend(marker, now)).isTrue();
  }
}
