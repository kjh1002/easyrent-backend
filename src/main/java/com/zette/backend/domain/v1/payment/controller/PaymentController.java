package com.zette.backend.domain.v1.payment.controller;

import com.zette.backend.domain.v1.payment.dto.request.PaymentFailCallbackRequest;
import com.zette.backend.domain.v1.payment.dto.request.PaymentPrepareRequest;
import com.zette.backend.domain.v1.payment.dto.request.PaymentSuccessCallbackRequest;
import com.zette.backend.domain.v1.payment.dto.request.PaymentTransferWebhookRequest;
import com.zette.backend.domain.v1.payment.dto.response.PaymentCancelResponse;
import com.zette.backend.domain.v1.payment.dto.response.PaymentDetailResponse;
import com.zette.backend.domain.v1.payment.dto.response.PaymentFailCallbackResponse;
import com.zette.backend.domain.v1.payment.dto.response.PaymentPageResponse;
import com.zette.backend.domain.v1.payment.dto.response.PaymentPrepareResponse;
import com.zette.backend.domain.v1.payment.dto.response.PaymentSuccessCallbackResponse;
import com.zette.backend.domain.v1.payment.dto.response.ReceiptResponse;
import com.zette.backend.domain.v1.payment.entity.Payment.PaymentStatus;
import com.zette.backend.domain.v1.payment.service.PaymentService;
import com.zette.backend.global.exception.CustomException;
import com.zette.backend.global.exception.ErrorCode;
import com.zette.backend.global.security.UserPrincipal;
import jakarta.servlet.http.HttpServletRequest;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** 결제 API - 준비, PG 콜백(success/fail), 내역 조회, 영수증 */
@RestController
@RequestMapping("/api/v1/payments")
@RequiredArgsConstructor
@Tag(name = "결제", description = "결제 API")
public class PaymentController {

  private final PaymentService paymentService;

  /**
   * 송금완료 webhook 공유 시크릿. 값이 설정된 경우에만 검증을 강제한다(빈 값=비파괴 기본, 기존 동작 유지).
   * 운영에선 반드시 설정하고, PG(다날)에 등록하는 webhook 요청에 이 토큰(헤더 X-Webhook-Token 또는 쿼리 token)이 실리게 구성한다.
   */
  @Value("${danal.webhook.secret:}")
  private String webhookSecret;

  @Operation(summary = "결제 준비", description = "월세 결제 주문 생성 (PG 연동용 orderId, merchantId 반환)")
  @ApiResponse(responseCode = "200", description = "성공")
  @PostMapping("/prepare")
  public ResponseEntity<PaymentPrepareResponse> prepare(
      @AuthenticationPrincipal UserPrincipal userPrincipal,
      @RequestBody @Valid PaymentPrepareRequest request) {
    PaymentPrepareResponse response = paymentService.prepare(userPrincipal.getId(), request);
    return ResponseEntity.ok(response);
  }

  @Operation(summary = "결제 성공 콜백", description = "PG 결제 완료 후 클라이언트가 호출 (PUBLIC)")
  @ApiResponse(responseCode = "200", description = "성공")
  @PostMapping("/success")
  public ResponseEntity<PaymentSuccessCallbackResponse> success(
      @RequestBody PaymentSuccessCallbackRequest request) {
    PaymentSuccessCallbackResponse response = paymentService.handleSuccess(request);
    return ResponseEntity.ok(response);
  }

  @Operation(summary = "결제 실패 콜백", description = "PG 결제 실패 시 클라이언트가 호출 (PUBLIC)")
  @ApiResponse(responseCode = "200", description = "성공")
  @PostMapping("/fail")
  public ResponseEntity<PaymentFailCallbackResponse> fail(
      @RequestBody PaymentFailCallbackRequest request) {
    PaymentFailCallbackResponse response = paymentService.handleFail(request);
    return ResponseEntity.ok(response);
  }

  @Operation(
      summary = "임대인 송금 완료 webhook",
      description = "PG사가 임대인 정산(송금) 완료 시 호출 (PUBLIC). 결제 transferredAt 세팅 + 계약 PAID 전이. 멱등.")
  @ApiResponse(responseCode = "200", description = "성공")
  @PostMapping("/webhook/transfer-complete")
  public ResponseEntity<Map<String, Object>> transferCompleteWebhook(
      @RequestBody PaymentTransferWebhookRequest request, HttpServletRequest httpRequest) {
    verifyWebhookSecret(httpRequest);
    return ResponseEntity.ok(paymentService.handleTransferCompleteWebhook(request));
  }

  /**
   * webhook 공유 시크릿 검증. {@code danal.webhook.secret} 이 설정된 경우에만 강제한다. 헤더 {@code X-Webhook-Token}
   * 우선, 없으면 쿼리 파라미터 {@code token} 을 본다(상수시간 비교). 미설정(빈 값)이면 검증 생략 → 기존 동작 유지(비파괴).
   */
  private void verifyWebhookSecret(HttpServletRequest req) {
    if (webhookSecret == null || webhookSecret.isBlank()) {
      return;
    }
    String provided = req.getHeader("X-Webhook-Token");
    if (provided == null || provided.isBlank()) {
      provided = req.getParameter("token");
    }
    if (provided == null
        || !MessageDigest.isEqual(
            webhookSecret.getBytes(StandardCharsets.UTF_8),
            provided.getBytes(StandardCharsets.UTF_8))) {
      throw new CustomException(ErrorCode.FORBIDDEN);
    }
  }

  /** PG 결제 실패 시 브라우저가 POST/GET으로 오는 URL. 프론트 실패 화면으로 302 리다이렉트 (GET도 지원해 500 방지). */
  @Operation(
      summary = "결제 실패 리다이렉트",
      description = "PG 실패 시 POST/GET 수신 후 프론트 GET으로 302 리다이렉트 (PUBLIC)")
  @ApiResponse(responseCode = "302", description = "프론트 실패 페이지로 리다이렉트")
  @PostMapping("/fail-redirect/{contractId}")
  public ResponseEntity<Void> failRedirectPost(
      @PathVariable Long contractId,
      @RequestParam(required = false) String redirect,
      @RequestParam(required = false) String code,
      @RequestParam(required = false) String message) {
    return buildFailRedirectResponse(contractId, redirect, code, message);
  }

  @GetMapping("/fail-redirect/{contractId}")
  public ResponseEntity<Void> failRedirectGet(
      @PathVariable Long contractId,
      @RequestParam(required = false) String redirect,
      @RequestParam(required = false) String code,
      @RequestParam(required = false) String message) {
    return buildFailRedirectResponse(contractId, redirect, code, message);
  }

  private ResponseEntity<Void> buildFailRedirectResponse(
      Long contractId, String redirect, String code, String message) {
    String base = "https://dev.zettepay.com/";
    if (redirect != null && !redirect.isBlank()) {
      String trimmed = redirect.trim();
      base = trimmed.endsWith("/") ? trimmed : trimmed + "/";
    }
    String path = "pay/proceed/" + contractId + "/fail";
    StringBuilder location = new StringBuilder(base).append(path);
    try {
      if (code != null && !code.isBlank()) {
        location.append("?code=").append(URLEncoder.encode(code, StandardCharsets.UTF_8));
        if (message != null && !message.isBlank()) {
          location.append("&message=").append(URLEncoder.encode(message, StandardCharsets.UTF_8));
        }
      } else if (message != null && !message.isBlank()) {
        location.append("?message=").append(URLEncoder.encode(message, StandardCharsets.UTF_8));
      }
    } catch (Exception e) {
      // 인코딩 예외 시 쿼리 없이 리다이렉트
    }
    try {
      HttpHeaders headers = new HttpHeaders();
      headers.setLocation(URI.create(location.toString()));
      return new ResponseEntity<>(headers, HttpStatus.FOUND);
    } catch (Exception e) {
      HttpHeaders headers = new HttpHeaders();
      headers.setLocation(URI.create("https://dev.zettepay.com/" + path));
      return new ResponseEntity<>(headers, HttpStatus.FOUND);
    }
  }

  /**
   * PG 결제 성공 시 브라우저가 POST(form-urlencoded)/GET 으로 오는 URL. 프론트 성공 화면으로 302 리다이렉트. 다날이 보낸 결제 결과
   * 파라미터(code/message/transactionId/orderId/method/amount) 를 query 로 forward.
   */
  @Operation(
      summary = "결제 성공 리다이렉트",
      description = "PG 성공 시 POST/GET 수신 후 프론트 GET으로 302 리다이렉트 (PUBLIC)")
  @ApiResponse(responseCode = "302", description = "프론트 성공 페이지로 리다이렉트")
  @PostMapping("/success-redirect/{contractId}")
  public ResponseEntity<Void> successRedirectPost(
      @PathVariable Long contractId,
      @RequestParam(required = false) String redirect,
      @RequestParam(required = false) String code,
      @RequestParam(required = false) String message,
      @RequestParam(required = false) String transactionId,
      @RequestParam(required = false) String orderId,
      @RequestParam(required = false) String method,
      @RequestParam(required = false) String amount) {
    return buildSuccessRedirectResponse(
        contractId, redirect, code, message, transactionId, orderId, method, amount);
  }

  @GetMapping("/success-redirect/{contractId}")
  public ResponseEntity<Void> successRedirectGet(
      @PathVariable Long contractId,
      @RequestParam(required = false) String redirect,
      @RequestParam(required = false) String code,
      @RequestParam(required = false) String message,
      @RequestParam(required = false) String transactionId,
      @RequestParam(required = false) String orderId,
      @RequestParam(required = false) String method,
      @RequestParam(required = false) String amount) {
    return buildSuccessRedirectResponse(
        contractId, redirect, code, message, transactionId, orderId, method, amount);
  }

  private ResponseEntity<Void> buildSuccessRedirectResponse(
      Long contractId,
      String redirect,
      String code,
      String message,
      String transactionId,
      String orderId,
      String method,
      String amount) {
    String base = "https://dev.zettepay.com/";
    if (redirect != null && !redirect.isBlank()) {
      String trimmed = redirect.trim();
      base = trimmed.endsWith("/") ? trimmed : trimmed + "/";
    }
    String path = "pay/proceed/" + contractId + "/success";
    StringBuilder location = new StringBuilder(base).append(path);
    try {
      boolean first = true;
      String[][] params = {
        {"code", code},
        {"message", message},
        {"transactionId", transactionId},
        {"orderId", orderId},
        {"method", method},
        {"amount", amount}
      };
      for (String[] p : params) {
        String key = p[0];
        String value = p[1];
        if (value == null || value.isBlank()) {
          continue;
        }
        location.append(first ? '?' : '&');
        location.append(key).append('=').append(URLEncoder.encode(value, StandardCharsets.UTF_8));
        first = false;
      }
    } catch (Exception e) {
      // 인코딩 예외 시 쿼리 없이 리다이렉트
    }
    try {
      HttpHeaders headers = new HttpHeaders();
      headers.setLocation(URI.create(location.toString()));
      return new ResponseEntity<>(headers, HttpStatus.FOUND);
    } catch (Exception e) {
      HttpHeaders headers = new HttpHeaders();
      headers.setLocation(URI.create("https://dev.zettepay.com/" + path));
      return new ResponseEntity<>(headers, HttpStatus.FOUND);
    }
  }

  @Operation(summary = "결제 내역 조회", description = "내 결제 목록 조회 (기간, 상태 필터, 페이징)")
  @ApiResponse(responseCode = "200", description = "성공")
  @GetMapping
  public ResponseEntity<PaymentPageResponse> getPayments(
      @AuthenticationPrincipal UserPrincipal userPrincipal,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate startDate,
      @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
          LocalDate endDate,
      @RequestParam(required = false) PaymentStatus status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "10") int size) {
    PaymentPageResponse response =
        paymentService.getPayments(userPrincipal.getId(), startDate, endDate, status, page, size);
    return ResponseEntity.ok(response);
  }

  @Operation(summary = "결제 상세 조회", description = "결제 ID로 상세 정보 조회")
  @ApiResponse(responseCode = "200", description = "성공")
  @GetMapping("/{id}")
  public ResponseEntity<PaymentDetailResponse> getPaymentDetail(
      @AuthenticationPrincipal UserPrincipal userPrincipal, @PathVariable Long id) {
    PaymentDetailResponse response = paymentService.getPaymentDetail(userPrincipal.getId(), id);
    return ResponseEntity.ok(response);
  }

  @Operation(summary = "결제 취소", description = "본인의 결제를 취소 (다날 cancel API 호출, 전체 취소)")
  @ApiResponse(responseCode = "200", description = "성공")
  @PostMapping("/{id}/cancel")
  public ResponseEntity<PaymentCancelResponse> cancelPayment(
      @AuthenticationPrincipal UserPrincipal userPrincipal, @PathVariable Long id) {
    PaymentCancelResponse response = paymentService.cancel(userPrincipal.getId(), id);
    return ResponseEntity.ok(response);
  }

  @Operation(summary = "영수증 조회", description = "결제 영수증 URL 조회")
  @ApiResponse(responseCode = "200", description = "성공")
  @GetMapping("/{id}/receipt")
  public ResponseEntity<ReceiptResponse> getReceipt(
      @AuthenticationPrincipal UserPrincipal userPrincipal, @PathVariable Long id) {
    ReceiptResponse response = paymentService.getReceipt(userPrincipal.getId(), id);
    return ResponseEntity.ok(response);
  }
}
