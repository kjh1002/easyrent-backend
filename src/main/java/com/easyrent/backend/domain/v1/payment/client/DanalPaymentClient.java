package com.easyrent.backend.domain.v1.payment.client;

import com.easyrent.backend.domain.v1.payment.dto.pg.DanalCancelRequest;
import com.easyrent.backend.domain.v1.payment.dto.pg.DanalCancelResponse;
import com.easyrent.backend.domain.v1.payment.dto.pg.DanalConfirmRequest;
import com.easyrent.backend.domain.v1.payment.dto.pg.DanalConfirmResponse;
import com.easyrent.backend.global.alert.AlertChannel;
import com.easyrent.backend.global.alert.AlertLevel;
import com.easyrent.backend.global.alert.AlertNotifier;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;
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
  private final String preSettlementMerchantId;
  private final String preSettlementAuthorizationHeader;
  private final AlertNotifier alertNotifier;

  public DanalPaymentClient(
      WebClient.Builder webClientBuilder,
      @Value("${danal.api.base-url}") String baseUrl,
      @Value("${danal.merchant-id}") String merchantId,
      @Value("${danal.api.secret-key:}") String secretKey,
      @Value("${danal.merchant-id-presettlement}") String preSettlementMerchantId,
      @Value("${danal.api.secret-key-presettlement:}") String preSettlementSecretKey,
      AlertNotifier alertNotifier) {
    this.merchantId = merchantId;
    this.authorizationHeader = buildBasicAuthHeader(secretKey);
    this.preSettlementMerchantId = preSettlementMerchantId;
    this.preSettlementAuthorizationHeader = buildBasicAuthHeader(preSettlementSecretKey);
    this.webClient = webClientBuilder.baseUrl(baseUrl).build();
    this.alertNotifier = alertNotifier;
  }

  /**
   * PG 연동 실패 알림.
   *
   * <p><b>금액·카드정보는 절대 싣지 않는다.</b> 주문/거래 식별자와 사유 코드만 넣는다 — 채널에서 거래 금액이 보이면 안 되고, 조사에 필요한 원본은 로그와 PG
   * 콘솔에 있다.
   */
  private void notifyPgFailure(String operation, String reference, String reason) {
    try {
      alertNotifier.send(
          AlertChannel.PAYMENT,
          AlertLevel.EXTERNAL,
          "외부 서비스 실패 — 다날 PG",
          "다날 " + operation + " 실패. 참조=" + reference + ", 사유=" + reason,
          Map.of("서비스", "danal-pg", "동작", operation, "참조", reference, "사유", reason),
          "external:danal-pg:" + operation + ":" + reason);
    } catch (Exception ignored) {
      // 알림 실패가 결제 흐름을 바꾸면 안 된다.
    }
  }

  private static String nullSafe(String value) {
    return (value == null || value.isBlank()) ? "-" : value;
  }

  /**
   * 결제 승인 — SUCCESS 이면 응답 반환, 아니면 CustomException 발생. preSettlement 이면 선정산 전용 가맹점(merchant-id +
   * secret-key)으로 호출한다.
   */
  public DanalConfirmResponse confirm(DanalConfirmRequest request, boolean preSettlement) {
    String merchantId = preSettlement ? preSettlementMerchantId : this.merchantId;
    String authorizationHeader =
        preSettlement ? preSettlementAuthorizationHeader : this.authorizationHeader;
    if (authorizationHeader == null) {
      log.error("다날 결제 승인 실패: danal.api.secret-key 미설정 (orderId={})", request.getOrderId());
      notifyPgFailure("승인", nullSafe(request.getOrderId()), "SECRET_KEY_MISSING");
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
        notifyPgFailure(
            "승인",
            nullSafe(request.getOrderId()),
            response != null ? nullSafe(response.getCode()) : "NO_RESPONSE");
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
      notifyPgFailure("승인", nullSafe(request.getOrderId()), "HTTP " + e.getStatusCode().value());
      throw new CustomException(ErrorCode.PG_APPROVE_FAILED);
    } catch (Exception e) {
      log.warn("다날 결제 승인 호출 실패: orderId={}, error={}", request.getOrderId(), e.getMessage());
      notifyPgFailure("승인", nullSafe(request.getOrderId()), e.getClass().getSimpleName());
      throw new CustomException(ErrorCode.PG_APPROVE_FAILED);
    }
  }

  /**
   * 결제 취소 — SUCCESS 이면 응답 반환, 아니면 CustomException 발생. preSettlement 이면 선정산 전용 가맹점(merchant-id +
   * secret-key)으로 호출한다.
   */
  public DanalCancelResponse cancel(DanalCancelRequest request, boolean preSettlement) {
    String merchantId = preSettlement ? preSettlementMerchantId : this.merchantId;
    String authorizationHeader =
        preSettlement ? preSettlementAuthorizationHeader : this.authorizationHeader;
    if (authorizationHeader == null) {
      log.error(
          "다날 결제 취소 실패: danal.api.secret-key 미설정 (transactionId={})", request.getTransactionId());
      notifyPgFailure("취소", nullSafe(request.getTransactionId()), "SECRET_KEY_MISSING");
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
        notifyPgFailure(
            "취소",
            nullSafe(request.getTransactionId()),
            response != null ? nullSafe(response.getCode()) : "NO_RESPONSE");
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
      notifyPgFailure(
          "취소", nullSafe(request.getTransactionId()), "HTTP " + e.getStatusCode().value());
      throw new CustomException(ErrorCode.PG_CANCEL_FAILED);
    } catch (Exception e) {
      log.warn(
          "다날 결제 취소 호출 실패: transactionId={}, error={}", request.getTransactionId(), e.getMessage());
      notifyPgFailure("취소", nullSafe(request.getTransactionId()), e.getClass().getSimpleName());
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
