package com.zette.backend.domain.v1.payment.client;

import com.zette.backend.domain.v1.payment.dto.pg.DanalCancelRequest;
import com.zette.backend.domain.v1.payment.dto.pg.DanalCancelResponse;
import com.zette.backend.domain.v1.payment.dto.pg.DanalConfirmRequest;
import com.zette.backend.domain.v1.payment.dto.pg.DanalConfirmResponse;
import com.zette.backend.global.exception.CustomException;
import com.zette.backend.global.exception.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * 다날 결제 승인 서버 API 클라이언트.
 *
 * <p>SDK 결제 완료 후 가맹점 서버가 호출하여 거래를 최종 확정한다. 클라이언트가 보낸 amount/transactionId 가 다날 측 원장과 일치해야만 SUCCESS
 * 응답이 떨어진다 — 위/변조 방어용 서버 검증 단계.
 */
@Slf4j
@Component
public class DanalPaymentClient {

  private static final String CONFIRM_PATH = "/payments/confirm";
  private static final String CANCEL_PATH = "/payments/cancel";
  private static final String CANCEL_TYPE_FULL = "C";
  private static final Duration TIMEOUT = Duration.ofSeconds(10);

  private final WebClient webClient;
  private final String merchantId;
  private final String authorizationHeader;

  public DanalPaymentClient(
      WebClient.Builder webClientBuilder,
      @Value("${danal.api.base-url}") String baseUrl,
      @Value("${danal.merchant-id}") String merchantId,
      @Value("${danal.api.secret-key:}") String secretKey) {
    this.merchantId = merchantId;
    this.authorizationHeader = buildBasicAuthHeader(secretKey);
    this.webClient = webClientBuilder.baseUrl(baseUrl).build();
  }

  /** 결제 승인 — SUCCESS 이면 응답 반환, 아니면 CustomException 발생. */
  public DanalConfirmResponse confirm(DanalConfirmRequest request) {
    if (authorizationHeader == null) {
      log.error("다날 결제 승인 실패: danal.api.secret-key 미설정 (orderId={})", request.getOrderId());
      throw new CustomException(ErrorCode.PG_APPROVE_FAILED);
    }

    try {
      DanalConfirmResponse response =
          webClient
              .post()
              .uri(CONFIRM_PATH)
              .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
              .contentType(MediaType.APPLICATION_JSON)
              .accept(MediaType.APPLICATION_JSON)
              .bodyValue(
                  DanalConfirmRequest.builder()
                      .method(request.getMethod())
                      .transactionId(request.getTransactionId())
                      .orderId(request.getOrderId())
                      .amount(request.getAmount())
                      .merchantId(merchantId)
                      .build())
              .retrieve()
              .bodyToMono(DanalConfirmResponse.class)
              .block(TIMEOUT);

      if (response == null || !response.isSuccess()) {
        log.warn(
            "다날 결제 승인 거절: orderId={}, code={}, message={}",
            request.getOrderId(),
            response != null ? response.getCode() : "null",
            response != null ? response.getMessage() : "null");
        throw new CustomException(ErrorCode.PG_APPROVE_FAILED);
      }
      return response;
    } catch (CustomException e) {
      throw e;
    } catch (WebClientResponseException e) {
      log.warn(
          "다날 결제 승인 HTTP 오류: orderId={}, status={}, body={}",
          request.getOrderId(),
          e.getStatusCode().value(),
          e.getResponseBodyAsString());
      throw new CustomException(ErrorCode.PG_APPROVE_FAILED);
    } catch (Exception e) {
      log.warn("다날 결제 승인 호출 실패: orderId={}, error={}", request.getOrderId(), e.getMessage());
      throw new CustomException(ErrorCode.PG_APPROVE_FAILED);
    }
  }

  /** 결제 취소 — SUCCESS 이면 응답 반환, 아니면 CustomException 발생. */
  public DanalCancelResponse cancel(DanalCancelRequest request) {
    if (authorizationHeader == null) {
      log.error(
          "다날 결제 취소 실패: danal.api.secret-key 미설정 (transactionId={})", request.getTransactionId());
      throw new CustomException(ErrorCode.PG_CANCEL_FAILED);
    }

    try {
      DanalCancelResponse response =
          webClient
              .post()
              .uri(CANCEL_PATH)
              .header(HttpHeaders.AUTHORIZATION, authorizationHeader)
              .contentType(MediaType.APPLICATION_JSON)
              .accept(MediaType.APPLICATION_JSON)
              .bodyValue(
                  DanalCancelRequest.builder()
                      .method(request.getMethod())
                      .transactionId(request.getTransactionId())
                      .amount(request.getAmount())
                      .merchantId(merchantId)
                      .cancelType(
                          request.getCancelType() != null
                              ? request.getCancelType()
                              : CANCEL_TYPE_FULL)
                      .cancelReason(request.getCancelReason())
                      .build())
              .retrieve()
              .bodyToMono(DanalCancelResponse.class)
              .block(TIMEOUT);

      if (response == null || !response.isSuccess()) {
        log.warn(
            "다날 결제 취소 거절: transactionId={}, code={}, message={}",
            request.getTransactionId(),
            response != null ? response.getCode() : "null",
            response != null ? response.getMessage() : "null");
        throw new CustomException(ErrorCode.PG_CANCEL_FAILED);
      }
      return response;
    } catch (CustomException e) {
      throw e;
    } catch (WebClientResponseException e) {
      log.warn(
          "다날 결제 취소 HTTP 오류: transactionId={}, status={}, body={}",
          request.getTransactionId(),
          e.getStatusCode().value(),
          e.getResponseBodyAsString());
      throw new CustomException(ErrorCode.PG_CANCEL_FAILED);
    } catch (Exception e) {
      log.warn(
          "다날 결제 취소 호출 실패: transactionId={}, error={}", request.getTransactionId(), e.getMessage());
      throw new CustomException(ErrorCode.PG_CANCEL_FAILED);
    }
  }

  private static String buildBasicAuthHeader(String secretKey) {
    if (secretKey == null || secretKey.isBlank()) {
      return null;
    }
    // 다날 Basic Auth: base64(secretKey + ":")
    String token =
        Base64.getEncoder().encodeToString((secretKey + ":").getBytes(StandardCharsets.UTF_8));
    return "Basic " + token;
  }
}
