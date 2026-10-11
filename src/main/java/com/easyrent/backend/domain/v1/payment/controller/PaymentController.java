package com.easyrent.backend.domain.v1.payment.controller;

import com.easyrent.backend.domain.v1.payment.dto.request.PaymentFailCallbackRequest;
import com.easyrent.backend.domain.v1.payment.dto.request.PaymentPrepareRequest;
import com.easyrent.backend.domain.v1.payment.dto.request.PaymentSuccessCallbackRequest;
import com.easyrent.backend.domain.v1.payment.dto.response.PaymentCancelResponse;
import com.easyrent.backend.domain.v1.payment.dto.response.PaymentDetailResponse;
import com.easyrent.backend.domain.v1.payment.dto.response.PaymentFailCallbackResponse;
import com.easyrent.backend.domain.v1.payment.dto.response.PaymentPageResponse;
import com.easyrent.backend.domain.v1.payment.dto.response.PaymentPrepareResponse;
import com.easyrent.backend.domain.v1.payment.dto.response.PaymentSuccessCallbackResponse;
import com.easyrent.backend.domain.v1.payment.dto.response.ReceiptResponse;
import com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentStatus;
import com.easyrent.backend.domain.v1.payment.service.PaymentService;
import com.easyrent.backend.global.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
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

  /** 결제 후 리다이렉트 기본 베이스(폴백). redirect 파라미터가 없거나 허용목록 밖일 때 이 값으로 돌려보낸다. 반드시 이지렌트 자체 도메인이어야 한다. */
  @Value("${app.redirect.default-base:https://easyrent.example.com/}")
  private String defaultRedirectBase;

  /** 결제 리다이렉트 허용 호스트 목록(콤마분리). 오픈 리다이렉트 방어용. */
  @Value("${app.redirect.allowed-hosts:}")
  private String allowedRedirectHostsRaw;

  /** 항상 '/' 로 끝나는 기본 베이스 반환. */
  private String defaultRedirectBase() {
    return defaultRedirectBase.endsWith("/") ? defaultRedirectBase : defaultRedirectBase + "/";
  }

  /**
   * 클라가 준 redirect 값의 호스트가 허용목록에 속할 때만 그 base 를 사용, 아니면 기본값으로 폴백. 빈 값/파싱 실패도 기본값(기존 동작 유지).
   *
   * @return 항상 '/' 로 끝나는 base URL
   */
  private String resolveRedirectBase(String redirect) {
    if (redirect == null || redirect.isBlank()) {
      return defaultRedirectBase();
    }
    String trimmed = redirect.trim();
    try {
      URI uri = URI.create(trimmed);
      String host = uri.getHost();
      if (host == null || !isAllowedHost(host)) {
        return defaultRedirectBase();
      }
    } catch (Exception e) {
      return defaultRedirectBase();
    }
    return trimmed.endsWith("/") ? trimmed : trimmed + "/";
  }

  /** host 가 허용목록의 한 도메인과 정확히 일치하거나 그 서브도메인이면 true. */
  private boolean isAllowedHost(String host) {
    if (allowedRedirectHostsRaw == null || allowedRedirectHostsRaw.isBlank()) {
      return false;
    }
    String h = host.toLowerCase();
    List<String> allowed = Arrays.asList(allowedRedirectHostsRaw.toLowerCase().split(","));
    for (String allowedHost : allowed) {
      String a = allowedHost.trim();
      if (a.isEmpty()) {
        continue;
      }
      if (h.equals(a) || h.endsWith("." + a)) {
        return true;
      }
    }
    return false;
  }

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
      @RequestParam(required = false) String message,
      @RequestParam(required = false) String orderId) {
    return buildFailRedirectResponse(contractId, redirect, code, message, orderId);
  }

  @GetMapping("/fail-redirect/{contractId}")
  public ResponseEntity<Void> failRedirectGet(
      @PathVariable Long contractId,
      @RequestParam(required = false) String redirect,
      @RequestParam(required = false) String code,
      @RequestParam(required = false) String message,
      @RequestParam(required = false) String orderId) {
    return buildFailRedirectResponse(contractId, redirect, code, message, orderId);
  }

  private ResponseEntity<Void> buildFailRedirectResponse(
      Long contractId, String redirect, String code, String message, String orderId) {
    String base = resolveRedirectBase(redirect);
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
      // 실패한 주문을 프론트가 정확히 지목하도록 orderId 전달 (없으면 프론트는 같은 계약의 최근 draft 사용)
      // 프론트 URL 과 PG 가 같은 이름으로 함께 보내면 "A,A" 로 합쳐지므로 첫 값만 쓴다
      String firstOrderId = orderId == null ? null : orderId.split(",")[0].trim();
      if (firstOrderId != null && !firstOrderId.isBlank()) {
        location
            .append(location.indexOf("?") >= 0 ? "&" : "?")
            .append("orderId=")
            .append(URLEncoder.encode(firstOrderId, StandardCharsets.UTF_8));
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
      headers.setLocation(URI.create(defaultRedirectBase() + path));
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
    String base = resolveRedirectBase(redirect);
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
      headers.setLocation(URI.create(defaultRedirectBase() + path));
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
