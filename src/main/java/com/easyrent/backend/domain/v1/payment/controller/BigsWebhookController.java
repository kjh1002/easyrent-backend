package com.easyrent.backend.domain.v1.payment.controller;

import com.easyrent.backend.domain.v1.payment.dto.bigs.BigsWebhookAck;
import com.easyrent.backend.domain.v1.payment.dto.bigs.BigsWebhookRequest;
import com.easyrent.backend.domain.v1.payment.service.TransferService;
import io.swagger.v3.oas.annotations.Hidden;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/**
 * 빅스페이먼츠 이체 결과 웹훅 수신부.
 *
 * <p>빅스 웹훅에는 서명/인증 헤더가 없어 콜백 URL 자체가 비밀이다 — 경로에 랜덤 토큰을 넣어 URL 을 등록하고, 토큰 불일치는 404 로 위장한다. 토큰은
 * BIGS_WEBHOOK_PATH_TOKEN 환경변수로 주입하며, 미설정이면 엔드포인트가 통째로 죽어 있다(업체 확정 전 기본 상태).
 *
 * <p>빅스는 HTTP 200 + body.code=S000 일 때만 성공으로 기록한다 — 처리 실패도 HTTP 200 에 P001/R001/S999 로 응답한다.
 */
@Slf4j
@Hidden
@RestController
@RequiredArgsConstructor
public class BigsWebhookController {

  private final TransferService transferService;

  @Value("${bigs.webhook.path-token:}")
  private String pathToken;

  @PostMapping("/api/v1/webhooks/bigs/{token}/transfer-result")
  public ResponseEntity<BigsWebhookAck> transferResult(
      @PathVariable String token, @RequestBody(required = false) BigsWebhookRequest request) {
    if (pathToken == null || pathToken.isBlank() || !constantTimeEquals(pathToken, token)) {
      return ResponseEntity.notFound().build();
    }
    try {
      return ResponseEntity.ok(transferService.handleWebhook(request));
    } catch (Exception e) {
      // 상세는 서비스에서 이미 로깅 — S999 를 받으면 빅스 측 재전송을 기대한다.
      return ResponseEntity.ok(BigsWebhookAck.serverError());
    }
  }

  private static boolean constantTimeEquals(String expected, String actual) {
    if (actual == null) {
      return false;
    }
    return MessageDigest.isEqual(
        expected.getBytes(StandardCharsets.UTF_8), actual.getBytes(StandardCharsets.UTF_8));
  }
}
