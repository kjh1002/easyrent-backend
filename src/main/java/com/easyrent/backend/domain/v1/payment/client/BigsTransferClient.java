package com.easyrent.backend.domain.v1.payment.client;

import com.easyrent.backend.domain.v1.payment.dto.bigs.BigsCertificateResponse;
import com.easyrent.backend.domain.v1.payment.dto.bigs.BigsReservationCancelResponse;
import com.easyrent.backend.domain.v1.payment.dto.bigs.BigsReservationItemsResponse;
import com.easyrent.backend.domain.v1.payment.dto.bigs.BigsTransferRegisterRequest;
import com.easyrent.backend.domain.v1.payment.dto.bigs.BigsTransferRegisterResponse;
import com.easyrent.backend.global.alert.AlertChannel;
import com.easyrent.backend.global.alert.AlertLevel;
import com.easyrent.backend.global.alert.AlertNotifier;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

/**
 * 빅스페이먼츠 테넌트 외부 이체 연동 API 클라이언트 (이체 API 명세서 v1.0 기준).
 *
 * <p>API Key 는 용도별로 분리되어 있다 — 등록용(다중/예약 이체 등록·취소·예약 조회)과 조회용(이체 확인증). 등록은 저장만 하는 단계이며 실제 이체는 빅스 내부
 * 절차로 실행되고, 결과는 웹훅으로 돌아온다.
 *
 * <p>지급대행 업체 확정 전까지는 bigs.* 설정이 비어 있고, 이때 모든 호출은 {@link ErrorCode#TRANSFER_NOT_CONFIGURED} 로 막힌다.
 */
@Slf4j
@Component
public class BigsTransferClient {

  private static final String REGISTER_PATH =
      "/api/v1/external/tenants/transfer-transactions/import";
  private static final String RESERVATION_REGISTER_PATH =
      "/api/v1/external/tenants/transfer-transactions/reservation/import";
  private static final String CERTIFICATE_PATH =
      "/api/v1/external/tenants/firm-banks/transfer-certificate";
  private static final String RESERVATION_ITEMS_PATH =
      "/api/v1/external/tenants/transfer-transactions/reservations/{requestId}/items";
  private static final String API_KEY_HEADER = "X-API-KEY";
  private static final Duration TIMEOUT = Duration.ofSeconds(10);

  private final WebClient webClient;
  private final String transferApiKey;
  private final String inquiryApiKey;
  private final AlertNotifier alertNotifier;

  public BigsTransferClient(
      WebClient.Builder webClientBuilder,
      @Value("${bigs.api.base-url:}") String baseUrl,
      @Value("${bigs.api.transfer-key:}") String transferApiKey,
      @Value("${bigs.api.inquiry-key:}") String inquiryApiKey,
      AlertNotifier alertNotifier) {
    this.webClient =
        (baseUrl == null || baseUrl.isBlank()) ? null : webClientBuilder.baseUrl(baseUrl).build();
    this.transferApiKey = blankToNull(transferApiKey);
    this.inquiryApiKey = blankToNull(inquiryApiKey);
    this.alertNotifier = alertNotifier;
  }

  /** 이체 등록 계열(등록·예약·취소) 사용 가능 여부 — base-url + 등록용 키가 모두 설정돼야 한다. */
  public boolean isTransferConfigured() {
    return webClient != null && transferApiKey != null;
  }

  /** 확인증 조회 사용 가능 여부. */
  public boolean isInquiryConfigured() {
    return webClient != null && inquiryApiKey != null;
  }

  /** 다중 이체 등록 — 저장 성공 시 requestId 반환. 즉시 은행 이체가 실행되는 것은 아니다. */
  public BigsTransferRegisterResponse registerTransfers(BigsTransferRegisterRequest request) {
    return register(REGISTER_PATH, "이체등록", request);
  }

  /** 예약 이체 등록 — 모든 항목에 reservedTransferAt 필수. RESERVE 상태로 저장되고 30분 주기 배치로 실행된다. */
  public BigsTransferRegisterResponse registerReservedTransfers(
      BigsTransferRegisterRequest request) {
    return register(RESERVATION_REGISTER_PATH, "예약이체등록", request);
  }

  private BigsTransferRegisterResponse register(
      String path, String operation, BigsTransferRegisterRequest request) {
    requireTransferConfigured(operation);
    String reference = firstClientNote(request);
    try {
      BigsTransferRegisterResponse response =
          webClient
              .post()
              .uri(path)
              .header(API_KEY_HEADER, transferApiKey)
              .contentType(MediaType.APPLICATION_JSON)
              .accept(MediaType.APPLICATION_JSON)
              .bodyValue(request)
              .retrieve()
              .bodyToMono(BigsTransferRegisterResponse.class)
              .block(TIMEOUT);

      if (response == null || !response.isSuccess()) {
        String code =
            response != null && response.getResult() != null
                ? String.valueOf(response.getResult().getCode())
                : "NO_RESPONSE";
        log.warn("빅스 {} 거절: reference={}, code={}", operation, reference, code);
        notifyFailure(operation, reference, code);
        throw new CustomException(ErrorCode.TRANSFER_REGISTER_FAILED);
      }
      log.info(
          "빅스 {} 성공: reference={}, requestId={}, count={}",
          operation,
          reference,
          response.getPayload().getRequestId(),
          response.getPayload().getCount());
      return response;
    } catch (CustomException e) {
      throw e;
    } catch (WebClientResponseException e) {
      log.warn(
          "빅스 {} HTTP 오류: reference={}, status={}, body={}",
          operation,
          reference,
          e.getStatusCode().value(),
          e.getResponseBodyAsString());
      notifyFailure(operation, reference, "HTTP " + e.getStatusCode().value());
      throw new CustomException(ErrorCode.TRANSFER_REGISTER_FAILED);
    } catch (Exception e) {
      log.warn("빅스 {} 호출 실패: reference={}, error={}", operation, reference, e.getMessage());
      notifyFailure(operation, reference, e.getClass().getSimpleName());
      throw new CustomException(ErrorCode.TRANSFER_REGISTER_FAILED);
    }
  }

  /**
   * 이체 확인증 URL 조회 — 웹훅으로 받은 transferTransactionId 사용. 확인증 미발급이면 null 을 반환한다(호출 자체는 성공). 조회용 API Key
   * 를 쓴다.
   */
  public String getCertificateUrl(String transferTransactionId) {
    if (!isInquiryConfigured()) {
      log.warn("빅스 확인증 조회 불가: bigs.api.inquiry-key 미설정");
      throw new CustomException(ErrorCode.TRANSFER_NOT_CONFIGURED);
    }
    try {
      BigsCertificateResponse response =
          webClient
              .post()
              .uri(CERTIFICATE_PATH)
              .header(API_KEY_HEADER, inquiryApiKey)
              .contentType(MediaType.APPLICATION_JSON)
              .accept(MediaType.APPLICATION_JSON)
              .bodyValue(Map.of("transferTransactionId", transferTransactionId))
              .retrieve()
              .bodyToMono(BigsCertificateResponse.class)
              .block(TIMEOUT);

      if (response == null || !response.isSuccess()) {
        log.warn("빅스 확인증 조회 거절: trxId={}", transferTransactionId);
        throw new CustomException(ErrorCode.TRANSFER_CERTIFICATE_FAILED);
      }
      return response.certificateUrl();
    } catch (CustomException e) {
      throw e;
    } catch (WebClientResponseException e) {
      log.warn(
          "빅스 확인증 조회 HTTP 오류: trxId={}, status={}",
          transferTransactionId,
          e.getStatusCode().value());
      throw new CustomException(ErrorCode.TRANSFER_CERTIFICATE_FAILED);
    } catch (Exception e) {
      log.warn("빅스 확인증 조회 실패: trxId={}, error={}", transferTransactionId, e.getMessage());
      throw new CustomException(ErrorCode.TRANSFER_CERTIFICATE_FAILED);
    }
  }

  /** 예약 이체 목록 조회 — items[].id 는 취소 API 의 itemIds 로 쓴다. 등록용 API Key 를 쓴다. */
  public BigsReservationItemsResponse listReservationItems(String requestId) {
    requireTransferConfigured("예약이체조회");
    try {
      BigsReservationItemsResponse response =
          webClient
              .get()
              .uri(RESERVATION_ITEMS_PATH, requestId)
              .header(API_KEY_HEADER, transferApiKey)
              .accept(MediaType.APPLICATION_JSON)
              .retrieve()
              .bodyToMono(BigsReservationItemsResponse.class)
              .block(TIMEOUT);

      if (response == null || !response.isSuccess()) {
        log.warn("빅스 예약이체 조회 거절: requestId={}", requestId);
        throw new CustomException(ErrorCode.TRANSFER_RESERVATION_QUERY_FAILED);
      }
      return response;
    } catch (CustomException e) {
      throw e;
    } catch (WebClientResponseException e) {
      log.warn("빅스 예약이체 조회 HTTP 오류: requestId={}, status={}", requestId, e.getStatusCode().value());
      throw new CustomException(ErrorCode.TRANSFER_RESERVATION_QUERY_FAILED);
    } catch (Exception e) {
      log.warn("빅스 예약이체 조회 실패: requestId={}, error={}", requestId, e.getMessage());
      throw new CustomException(ErrorCode.TRANSFER_RESERVATION_QUERY_FAILED);
    }
  }

  /**
   * 예약 이체 취소 — 실행 전(RESERVE) 항목만 가능. 취소 불가 상태가 하나라도 섞이면 전체가 409 로 실패한다. 이미 CANCELED 인 항목은 멱등 처리된다.
   */
  public BigsReservationCancelResponse cancelReservationItems(
      String requestId, List<Long> itemIds) {
    requireTransferConfigured("예약이체취소");
    try {
      BigsReservationCancelResponse response =
          webClient
              .method(HttpMethod.DELETE)
              .uri(RESERVATION_ITEMS_PATH, requestId)
              .header(API_KEY_HEADER, transferApiKey)
              .contentType(MediaType.APPLICATION_JSON)
              .accept(MediaType.APPLICATION_JSON)
              .bodyValue(Map.of("itemIds", itemIds))
              .retrieve()
              .bodyToMono(BigsReservationCancelResponse.class)
              .block(TIMEOUT);

      if (response == null || !response.isSuccess()) {
        log.warn("빅스 예약이체 취소 거절: requestId={}, itemIds={}", requestId, itemIds);
        notifyFailure("예약이체취소", requestId, "REJECTED");
        throw new CustomException(ErrorCode.TRANSFER_CANCEL_FAILED);
      }
      return response;
    } catch (CustomException e) {
      throw e;
    } catch (WebClientResponseException e) {
      log.warn("빅스 예약이체 취소 HTTP 오류: requestId={}, status={}", requestId, e.getStatusCode().value());
      notifyFailure("예약이체취소", requestId, "HTTP " + e.getStatusCode().value());
      throw new CustomException(ErrorCode.TRANSFER_CANCEL_FAILED);
    } catch (Exception e) {
      log.warn("빅스 예약이체 취소 실패: requestId={}, error={}", requestId, e.getMessage());
      notifyFailure("예약이체취소", requestId, e.getClass().getSimpleName());
      throw new CustomException(ErrorCode.TRANSFER_CANCEL_FAILED);
    }
  }

  private void requireTransferConfigured(String operation) {
    if (!isTransferConfigured()) {
      log.warn("빅스 {} 불가: bigs.api.base-url / bigs.api.transfer-key 미설정", operation);
      throw new CustomException(ErrorCode.TRANSFER_NOT_CONFIGURED);
    }
  }

  /** 외부 이체 실패 알림. 다날과 동일 원칙 — <b>금액·계좌정보는 절대 싣지 않는다.</b> 식별자(orderId/requestId)와 사유 코드만 넣는다. */
  private void notifyFailure(String operation, String reference, String reason) {
    try {
      alertNotifier.send(
          AlertChannel.PAYMENT,
          AlertLevel.EXTERNAL,
          "외부 서비스 실패 — 빅스페이먼츠 이체",
          "빅스 " + operation + " 실패. 참조=" + nullSafe(reference) + ", 사유=" + reason,
          Map.of("서비스", "bigs-transfer", "동작", operation, "참조", nullSafe(reference), "사유", reason),
          "external:bigs-transfer:" + operation + ":" + reason);
    } catch (Exception ignored) {
      // 알림 실패가 이체 흐름을 바꾸면 안 된다.
    }
  }

  private static String firstClientNote(BigsTransferRegisterRequest request) {
    if (request == null || request.getTransfers() == null || request.getTransfers().isEmpty()) {
      return "-";
    }
    return nullSafe(request.getTransfers().get(0).getClientNote());
  }

  private static String nullSafe(String value) {
    return (value == null || value.isBlank()) ? "-" : value;
  }

  private static String blankToNull(String value) {
    return (value == null || value.isBlank()) ? null : value;
  }
}
