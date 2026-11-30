package com.easyrent.backend.global.alert;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

public final class StartupFailureAlert {

  static final Duration QUIET = Duration.ofMinutes(30);

  private static final Duration HTTP_TIMEOUT = Duration.ofSeconds(5);

  private StartupFailureAlert() {}

  public static void send(Throwable failure) {
    try {
      Map<String, String> env = System.getenv();
      String webhook = env.getOrDefault("DISCORD_WEBHOOK_SYSTEM", "");
      if (webhook.isBlank() || "false".equalsIgnoreCase(env.get("ALERT_ENABLED"))) {
        return;
      }
      Path marker = marker(env);
      if (!shouldSend(marker, Instant.now())) {
        return;
      }
      HttpClient client = HttpClient.newBuilder().connectTimeout(HTTP_TIMEOUT).build();
      HttpResponse<Void> response =
          client.send(
              HttpRequest.newBuilder(URI.create(webhook.trim()))
                  .timeout(HTTP_TIMEOUT)
                  .header("Content-Type", "application/json; charset=utf-8")
                  .POST(
                      HttpRequest.BodyPublishers.ofString(
                          payload(env.getOrDefault("LOG_NODE_NAME", "unknown"), failure),
                          StandardCharsets.UTF_8))
                  .build(),
              HttpResponse.BodyHandlers.discarding());
      if (response.statusCode() / 100 == 2) {
        Files.createDirectories(marker.getParent());
        Files.writeString(marker, Instant.now().toString());
      }
    } catch (Throwable ignored) {
      Thread.yield();
    }
  }

  public static void clear() {
    try {
      Files.deleteIfExists(marker(System.getenv()));
    } catch (Throwable ignored) {
      Thread.yield();
    }
  }

  static boolean shouldSend(Path marker, Instant now) {
    try {
      return !Files.exists(marker)
          || Files.getLastModifiedTime(marker).toInstant().isBefore(now.minus(QUIET));
    } catch (Exception e) {
      return true;
    }
  }

  static String payload(String node, Throwable failure) {
    Throwable root = failure;
    while (root.getCause() != null && root.getCause() != root) {
      root = root.getCause();
    }
    String cause =
        AlertSanitizer.text(root.getClass().getSimpleName() + ": " + root.getMessage(), 600)
            .replace("```", "'''");
    ObjectMapper mapper = new ObjectMapper();
    ObjectNode embed = mapper.createObjectNode();
    embed.put("title", AlertLevel.CRITICAL.emoji() + " 서버 기동 실패 — 재시작 반복 중");
    embed.put("color", Integer.parseInt(AlertLevel.CRITICAL.color().substring(1), 16));
    embed.put(
        "description",
        "```\n" + cause + "\n```\n컨테이너가 자동으로 다시 시도합니다. 같은 서버의 반복 실패는 30분에 한 번만 알립니다.");
    ObjectNode field = embed.putArray("fields").addObject();
    field.put("name", "노드");
    field.put("value", node);
    field.put("inline", true);
    ObjectNode root2 = mapper.createObjectNode();
    root2.putArray("embeds").add(embed);
    root2.putObject("allowed_mentions").putArray("parse");
    return root2.toString();
  }

  private static Path marker(Map<String, String> env) {
    return Path.of(env.getOrDefault("LOG_DIR", "/app/logs"), ".startup-failure-alert");
  }
}
