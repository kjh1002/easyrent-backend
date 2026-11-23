package com.easyrent.backend.domain.v1.payment.service;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.notification.alimtalk.AlimTalkService;
import com.easyrent.backend.domain.v1.payment.client.BigsTransferClient;
import com.easyrent.backend.domain.v1.payment.dto.bigs.BigsReservationItemsResponse;
import com.easyrent.backend.domain.v1.payment.dto.bigs.BigsTransferItem;
import com.easyrent.backend.domain.v1.payment.dto.bigs.BigsTransferRegisterRequest;
import com.easyrent.backend.domain.v1.payment.dto.bigs.BigsTransferRegisterResponse;
import com.easyrent.backend.domain.v1.payment.dto.bigs.BigsWebhookAck;
import com.easyrent.backend.domain.v1.payment.dto.bigs.BigsWebhookRequest;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentStatus;
import com.easyrent.backend.domain.v1.payment.entity.TransferRequest;
import com.easyrent.backend.domain.v1.payment.entity.TransferRequest.TransferStatus;
import com.easyrent.backend.domain.v1.payment.enums.ReceiverBankCode;
import com.easyrent.backend.domain.v1.payment.repository.PaymentRepository;
import com.easyrent.backend.domain.v1.payment.repository.TransferRequestRepository;
import com.easyrent.backend.global.alert.AlertChannel;
import com.easyrent.backend.global.alert.AlertLevel;
import com.easyrent.backend.global.alert.AlertNotifier;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.service.EncryptionService;
import com.easyrent.backend.global.util.MaskingUtil;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 빅스페이먼츠 지급대행(임대인 이체) 오케스트레이션.
 *
 * <p>전체 플로우: 세입자 카드결제(다날 승인) + 예약이체 등록(송금일 09:00, 쌍으로) → 송금일에 빅스 배치 실행 → 결과 웹훅 수신 → 송금완료 전이 + 이체
 * 확인증 첨부. 결제 취소는 빅스 예약 취소 → 다날 취소 순서로 쌍을 이룬다 — 둘 다 성공해야 진짜 취소. 기존 어드민 수동 플로우(빅스 콘솔 이체 +
 * transfer-complete + 확인증 업로드)를 대체하되, 어드민 API 는 백업 경로로 남는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TransferService {

  /** 이체 등록 시 가맹점/영업점명. */
  private static final String MERCHANT_NAME = "이지렌트";

  /** 입금통장 적요 최대 길이(빅스 제약 10자). */
  private static final int RECEIVER_CONTENT_MAX = 10;

  /** 예금주명 최대 길이(빅스 제약 30자). */
  private static final int ACCOUNT_HOLDER_MAX = 30;

  private static final int MANUAL_SHEET_MAX = 10;

  /**
   * 예약 이체 실행 시각 — 송금일 당일 09:00. 사용자 취소 기한(D-1 23:00) 이후이며, 빅스 배치(30분 주기)가 이 시각 이후 첫 배치에서 실행한다. 당일
   * 선정산처럼 등록 시점에 이미 지난 시각이면 다음 배치에서 즉시 실행된다.
   */
  private static final LocalTime RESERVED_TRANSFER_TIME = LocalTime.of(9, 0);

  private static final DateTimeFormatter BIGS_RESERVED_AT_FORMAT =
      DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");

  private final PaymentRepository paymentRepository;
  private final TransferRequestRepository transferRequestRepository;
  private final BigsTransferClient bigsTransferClient;
  private final EncryptionService encryptionService;
  private final AlertNotifier alertNotifier;
  private final ReferralRewardService referralRewardService;
  private final AlimTalkService alimTalkService;

  @Value("${bigs.disbursement-account-id:}")
  private Long disbursementAccountId;

  @Value("${bigs.presettlement-disbursement-account-id:}")
  private Long preSettlementDisbursementAccountId;

  @Value("${bigs.firm-bank-id:}")
  private String firmBankId;

  @Value("${bigs.user-id:}")
  private String bigsUserId;

  @Value("${bigs.operators:}")
  private String operatorsConfig;

  /** 빅스 연동값이 전부 채워져 결제 플로우에 이체 페어링을 붙일 수 있는 상태인지. false 면 결제 승인/취소는 빅스 없이 기존(수동 운영) 동작을 유지한다. */
  public boolean isEnabled() {
    return (!firmBankId.isBlank()
            || (disbursementAccountId != null && preSettlementDisbursementAccountId != null))
        && !bigsUserId.isBlank()
        && bigsTransferClient.isTransferConfigured();
  }

  /** 어드민 화면에서 이체 요청자로 고를 수 있는 TA 사용자 이름 목록(bigs.operators 의 선언 순서). */
  public List<String> operatorNames() {
    return List.copyOf(operators().keySet());
  }

  private Map<String, String> operators() {
    Map<String, String> result = new LinkedHashMap<>();
    for (String entry : operatorsConfig.split(",")) {
      String[] parts = entry.trim().split(":", 2);
      if (parts.length == 2 && !parts[0].isBlank() && !parts[1].isBlank()) {
        result.put(parts[0].trim(), parts[1].trim());
      }
    }
    return result;
  }

  /**
   * 결제 1건에 대한 임대인 이체를 빅스에 등록한다. 등록은 저장 단계일 뿐이며 실제 이체 결과는 웹훅으로 확정된다.
   *
   * <p>이체 금액 = 결제 준비 시 고정한 baseAmount(계약의 월세 + 관리비). 세입자 결제금액(finalAmount)이 아니다 — 쿠폰/포인트 할인과 수수료는
   * 이지렌트 몫이고 임대인은 계약 금액 전액을 받는다.
   */
  @Transactional
  public Map<String, Object> registerForPayment(Long paymentId, String operator) {
    if (!isEnabled()) {
      throw new CustomException(ErrorCode.TRANSFER_NOT_CONFIGURED);
    }
    String userId = bigsUserId;
    if (operator != null && !operator.isBlank()) {
      userId = operators().get(operator.trim());
      if (userId == null) {
        throw new CustomException(ErrorCode.TRANSFER_OPERATOR_UNKNOWN);
      }
    }

    Payment payment =
        paymentRepository
            .findById(paymentId)
            .orElseThrow(() -> new CustomException(ErrorCode.PAYMENT_NOT_FOUND));
    Contract contract = payment.getContract();

    // 어드민 송금완료 처리와 동일한 상태 가드 — TRANSFERRING 사이클의 미송금 결제만 대상.
    if (payment.getStatus() != PaymentStatus.COMPLETED
        || payment.getTransferredAt() != null
        || payment.getCancelledAt() != null
        || payment.isCancelPending()
        || contract.getStatus() != ContractStatus.TRANSFERRING) {
      throw new CustomException(ErrorCode.PAYMENT_NOT_TRANSFERABLE);
    }

    // 이미 등록해서 결과 대기 중이거나 성공한 이체가 있으면 중복 등록 차단(실패 건은 재등록 허용).
    if (transferRequestRepository.existsByPaymentIdAndStatusIn(
        paymentId, List.of(TransferStatus.REGISTERED, TransferStatus.SUCCESS))) {
      throw new CustomException(ErrorCode.TRANSFER_ALREADY_REQUESTED);
    }

    TransferRequest transferRequest = register(payment, contract, null, userId);
    try {
      alertNotifier.send(
          AlertChannel.PAYMENT,
          AlertLevel.INFO,
          "임대인 이체 등록 — 빅스에서 실행 필요",
          "어드민에서 임대인 이체가 등록됐습니다. 빅스 관리 화면(계좌 > API 이체)에서 실행하세요. 주문=" + payment.getOrderId(),
          Map.of("결제ID", String.valueOf(payment.getId()), "orderId", payment.getOrderId()),
          "transfer-registered:" + payment.getOrderId());
    } catch (Exception e) {
      log.warn("이체 등록 알림 발송 실패: paymentId={}", payment.getId(), e);
    }

    Map<String, Object> result = new HashMap<>();
    result.put("message", "이체가 등록되었습니다. 결과는 웹훅으로 확정됩니다.");
    result.put("transferRequestId", transferRequest.getId());
    result.put("bigsRequestId", transferRequest.getBigsRequestId());
    result.put("amount", transferRequest.getAmount());
    result.put("bankCode", transferRequest.getBankCode());
    return result;
  }

  /**
   * 결제 승인 성공 시 호출 — 송금일(nextPaymentDate) 09:00 예약 이체를 빅스에 등록한다. 다날 승인과 쌍으로 묶이는 등록 경로: 호출부(결제 성공
   * 플로우)는 이 등록이 실패하면 다날 승인을 보상 취소하고 결제를 실패시켜야 한다("둘 다 성공해야 결제 성공").
   *
   * <p>{@link #isEnabled()} 가 true 일 때만 호출할 것.
   */
  @Transactional
  public int failGeneralForPayment(Long paymentId, String reason) {
    List<TransferRequest> general =
        transferRequestRepository.findByPaymentIdOrderByIdDesc(paymentId).stream()
            .filter(r -> r.getStatus() == TransferStatus.REGISTERED)
            .filter(r -> r.getReservedTransferAt() == null)
            .toList();
    general.forEach(r -> r.markFailed(null, reason));
    return general.size();
  }

  @Transactional
  public int releaseForPayment(Long paymentId) {
    List<TransferRequest> releasable =
        transferRequestRepository.findByPaymentIdOrderByIdDesc(paymentId).stream()
            .filter(r -> r.getStatus() == TransferStatus.REGISTERED)
            .filter(r -> r.getReservedTransferAt() == null)
            .toList();
    if (releasable.isEmpty()) {
      throw new CustomException(ErrorCode.TRANSFER_NOT_RELEASABLE);
    }
    releasable.forEach(TransferRequest::markCanceled);
    log.info("이체 등록 해제: paymentId={}, count={}", paymentId, releasable.size());
    return releasable.size();
  }

  @Transactional
  public TransferRequest registerReservedForPayment(Payment payment) {
    Contract contract = payment.getContract();
    if (transferRequestRepository.existsByPaymentIdAndStatusIn(
        payment.getId(), List.of(TransferStatus.REGISTERED, TransferStatus.SUCCESS))) {
      throw new CustomException(ErrorCode.TRANSFER_ALREADY_REQUESTED);
    }
    if (contract.getNextPaymentDate() == null) {
      log.warn("예약이체 등록 불가 — 송금일 없음: paymentId={}", payment.getId());
      throw new CustomException(ErrorCode.TRANSFER_REGISTER_FAILED);
    }
    LocalDateTime reservedAt = contract.getNextPaymentDate().atTime(RESERVED_TRANSFER_TIME);
    return register(payment, contract, reservedAt, bigsUserId);
  }

  /**
   * 결제 취소 시 호출 — 실행 전 예약 이체를 빅스에서 취소한다. 다날 결제취소와 쌍으로 묶이는 취소 경로: 호출부는 반드시 이 메서드를 <b>다날 취소보다 먼저</b>
   * 호출하고, 여기서 예외가 나면 다날 취소로 진행하면 안 된다("둘 다 성공해야 진짜 취소").
   *
   * @return true = 빅스 예약을 취소함(이후 다날 취소가 실패하면 호출부가 정합성 알림을 남긴다), false = 취소할 예약 자체가 없음(빅스 미사용 결제)
   * @throws CustomException 예약이 있는데 취소할 수 없는 경우 — 미설정(TRANSFER_NOT_CONFIGURED), 이미 실행
   *     단계(TRANSFER_CANCEL_FAILED) 등
   */
  @Transactional
  public boolean cancelReservedForPayment(Payment payment) {
    List<TransferRequest> active =
        transferRequestRepository.findByPaymentIdOrderByIdDesc(payment.getId()).stream()
            .filter(r -> r.getStatus() == TransferStatus.REGISTERED)
            .toList();
    if (active.isEmpty()) {
      return false;
    }
    // 예약이 살아있는데 연동 설정이 빠져 있으면 취소 자체가 불가능 — 다날 취소로 진행하면 임대인 이체만 나가버린다.
    if (!isEnabled()) {
      log.error("예약이체 취소 불가 — bigs 설정 누락 상태에서 활성 예약 존재: paymentId={}", payment.getId());
      throw new CustomException(ErrorCode.TRANSFER_NOT_CONFIGURED);
    }

    for (TransferRequest row : active) {
      BigsReservationItemsResponse items =
          bigsTransferClient.listReservationItems(row.getBigsRequestId());
      BigsReservationItemsResponse.Item item =
          items.getPayload() == null || items.getPayload().getItems() == null
              ? null
              : items.getPayload().getItems().stream()
                  .filter(i -> row.getClientNote().equals(i.getClientNote()))
                  .findFirst()
                  .orElse(null);
      if (item == null) {
        log.error(
            "예약이체 취소 불가 — 빅스에서 항목을 찾지 못함: paymentId={}, bigsRequestId={}",
            payment.getId(),
            row.getBigsRequestId());
        throw new CustomException(ErrorCode.TRANSFER_CANCEL_FAILED);
      }
      if ("CANCELED".equals(item.getStatus())) {
        // 이전 시도에서 빅스만 취소되고 우리 상태가 안 남은 경우 — 멱등 처리.
        row.markCanceled();
        continue;
      }
      if (!item.isCancelable()) {
        // PROCESSING/RESERVE_SENT/ERROR — 이미 실행 단계로 넘어가 취소 불가. 결제 취소 전체를 중단한다.
        log.error(
            "예약이체 취소 불가 — 이미 실행 단계: paymentId={}, itemStatus={}",
            payment.getId(),
            item.getStatus());
        throw new CustomException(ErrorCode.TRANSFER_CANCEL_FAILED);
      }
      bigsTransferClient.cancelReservationItems(row.getBigsRequestId(), List.of(item.getId()));
      row.markCanceled();
      log.info(
          "예약이체 취소 완료: paymentId={}, bigsRequestId={}, itemId={}",
          payment.getId(),
          row.getBigsRequestId(),
          item.getId());
    }
    return true;
  }

  /** 공통 등록 경로 — 검증 + 빅스 호출(reservedAt null 이면 즉시 이체, 아니면 예약 이체) + 추적 row 저장. */
  private TransferRequest register(
      Payment payment, Contract contract, LocalDateTime reservedAt, String userId) {
    BigsTransferItem item = buildItem(payment, contract, reservedAt);

    boolean direct = !firmBankId.isBlank();
    BigsTransferRegisterRequest request =
        BigsTransferRegisterRequest.builder()
            .firmBankId(direct ? firmBankId : null)
            .disbursementAccountId(
                direct
                    ? null
                    : payment.isPreSettlement()
                        ? preSettlementDisbursementAccountId
                        : disbursementAccountId)
            .userId(userId)
            .transfers(List.of(item))
            .build();

    BigsTransferRegisterResponse response =
        reservedAt != null
            ? bigsTransferClient.registerReservedTransfers(request)
            : bigsTransferClient.registerTransfers(request);

    return transferRequestRepository.save(
        TransferRequest.builder()
            .payment(payment)
            .bigsRequestId(response.getPayload().getRequestId())
            .clientNote(payment.getOrderId())
            .amount(item.getAmount())
            .bankCode(item.getBankCode())
            .reservedTransferAt(reservedAt)
            .build());
  }

  @Transactional(readOnly = true)
  public List<BigsTransferItem> buildManualTransferItems(List<Long> paymentIds) {
    if (paymentIds == null || paymentIds.isEmpty() || paymentIds.size() > MANUAL_SHEET_MAX) {
      throw new CustomException(ErrorCode.INVALID_INPUT);
    }
    List<Long> ids = paymentIds.stream().distinct().toList();
    Map<Long, Payment> payments = new HashMap<>();
    paymentRepository.findAllById(ids).forEach(p -> payments.put(p.getId(), p));
    return ids.stream()
        .map(
            id -> {
              Payment payment = payments.get(id);
              if (payment == null) {
                throw new CustomException(ErrorCode.PAYMENT_NOT_FOUND);
              }
              Contract contract = payment.getContract();
              if (payment.getStatus() != PaymentStatus.COMPLETED
                  || payment.getTransferredAt() != null
                  || payment.getCancelledAt() != null
                  || payment.isCancelPending()
                  || (contract.getStatus() != ContractStatus.SCHEDULED
                      && contract.getStatus() != ContractStatus.TRANSFERRING)) {
                throw new CustomException(ErrorCode.PAYMENT_NOT_TRANSFERABLE);
              }
              return buildItem(payment, contract, null);
            })
        .toList();
  }

  private BigsTransferItem buildItem(Payment payment, Contract contract, LocalDateTime reservedAt) {
    String bankCode =
        ReceiverBankCode.findCode(contract.getLandlordBankName())
            .orElseThrow(
                () -> {
                  log.warn(
                      "이체 등록 불가 — 미매핑 은행: paymentId={}, bankName={}",
                      payment.getId(),
                      contract.getLandlordBankName());
                  return new CustomException(ErrorCode.TRANSFER_BANK_UNSUPPORTED);
                });

    String decrypted = encryptionService.decrypt(contract.getLandlordAccountNumber());
    String accountNumber = decrypted == null ? "" : decrypted.replaceAll("\\D", "");
    if (accountNumber.isEmpty() || accountNumber.length() > 14) {
      log.warn(
          "이체 등록 불가 — 계좌번호 형식 오류: paymentId={}, account={}",
          payment.getId(),
          MaskingUtil.maskAccountNumber(accountNumber));
      throw new CustomException(ErrorCode.TRANSFER_REGISTER_FAILED);
    }

    BigDecimal amount = payment.getBaseAmount();
    if (amount == null || amount.signum() <= 0 || amount.compareTo(transferAmount(contract)) != 0) {
      log.warn("이체 등록 불가 — 금액 오류: paymentId={}, amount={}", payment.getId(), amount);
      throw new CustomException(ErrorCode.TRANSFER_REGISTER_FAILED);
    }

    return BigsTransferItem.builder()
        .amount(amount)
        .bankCode(bankCode)
        .accountNumber(accountNumber)
        .accountHolder(accountHolder(contract))
        .merchantName(MERCHANT_NAME)
        .receiverContent(receiverContent(payment, contract))
        .clientNote(payment.getOrderId())
        .reservedTransferAt(reservedAt != null ? BIGS_RESERVED_AT_FORMAT.format(reservedAt) : null)
        .build();
  }

  /**
   * 빅스 이체 결과 웹훅 처리. 빅스는 HTTP 200 + S000 만 성공으로 기록하므로 처리 실패도 HTTP 200 에 코드로 구분해 응답한다.
   *
   * <p>멱등: 같은 웹훅이 재전송돼도 이미 확정된 건은 건너뛰고 S000 을 반환한다.
   */
  @Transactional
  public BigsWebhookAck handleWebhook(BigsWebhookRequest request) {
    if (request == null
        || request.getRequestId() == null
        || request.getRequestId().isBlank()
        || request.getData() == null
        || request.getData().isEmpty()) {
      return BigsWebhookAck.paramError();
    }

    List<TransferRequest> rows =
        transferRequestRepository.findByBigsRequestId(request.getRequestId());
    if (rows.isEmpty()) {
      log.warn("빅스 웹훅 — 알 수 없는 requestId: {}", request.getRequestId());
      return BigsWebhookAck.requestIdError();
    }

    try {
      int matched = 0;
      for (BigsWebhookRequest.Item item : request.getData()) {
        TransferRequest row =
            rows.stream()
                .filter(r -> r.getClientNote().equals(item.getClientNote()))
                .findFirst()
                .orElse(null);
        if (row == null) {
          log.warn(
              "빅스 웹훅 — clientNote 불일치: requestId={}, clientNote={}",
              request.getRequestId(),
              item.getClientNote());
          continue;
        }
        matched++;
        if (row.isResolved()) {
          // 웹훅 재전송 — 이미 처리됨.
          continue;
        }
        if (item.isSuccess()) {
          applyTransferSuccess(row, item);
        } else {
          applyTransferFailure(row, item);
        }
      }
      return matched > 0 ? BigsWebhookAck.success() : BigsWebhookAck.paramError();
    } catch (Exception e) {
      // 컨트롤러가 HTTP 500 으로 응답한다(200 은 정상 수신·처리 완료 의미). 트랜잭션은 롤백된다.
      log.error("빅스 웹훅 처리 실패: requestId={}", request.getRequestId(), e);
      throw e;
    }
  }

  /** 이체 성공 — 송금완료 전이(어드민 completeTransfer 와 동일 효과) + 확인증 첨부. */
  private void applyTransferSuccess(TransferRequest row, BigsWebhookRequest.Item item) {
    row.markSuccess(item.getTransferTransactionId());

    // 확인증 조회 실패가 웹훅 처리를 깨면 안 된다 — URL 은 어드민 '증빙 나중 첨부'로 보완 가능.
    String certificateUrl = null;
    try {
      if (bigsTransferClient.isInquiryConfigured()) {
        certificateUrl = bigsTransferClient.getCertificateUrl(item.getTransferTransactionId());
        row.attachCertificateUrl(certificateUrl);
      }
    } catch (Exception e) {
      log.warn("이체 확인증 조회 실패(추후 수동 첨부 필요): trxId={}", item.getTransferTransactionId());
    }

    Payment payment = row.getPayment();
    Contract contract = payment.getContract();
    // SCHEDULED 도 허용: 예약이체는 송금일 아침 빅스 배치가 실행하므로, 계약을 TRANSFERRING 으로 올리는
    // 사이클 스케줄러보다 결과 웹훅이 먼저 도착할 수 있다.
    if (payment.getStatus() == PaymentStatus.COMPLETED
        && payment.getTransferredAt() == null
        && payment.getCancelledAt() == null
        && (contract.getStatus() == ContractStatus.TRANSFERRING
            || contract.getStatus() == ContractStatus.SCHEDULED)) {
      payment.setTransferredAt(LocalDateTime.now());
      contract.setStatus(ContractStatus.PAID);
      try {
        alimTalkService.sendTransferComplete(payment);
      } catch (Exception e) {
        log.warn("송금완료 알림톡 발송 실패: paymentId={}", payment.getId(), e);
      }
      // [혜택 종료 2026-10] 친구 초대 보상 지급 중단
      // referralRewardService.grantOnFirstTransfer(payment);
    } else {
      // 어드민이 이미 수동 송금완료 처리했거나 상태가 어긋난 경우 — 증빙만 기록하고 전이는 건드리지 않는다.
      log.warn(
          "빅스 웹훅 성공 수신했으나 송금완료 전이 불가 상태: paymentId={}, paymentStatus={}, contractStatus={}",
          payment.getId(),
          payment.getStatus(),
          contract.getStatus());
    }
    payment.attachTransferReceipt(certificateUrl, item.getTransferTransactionId());

    log.info(
        "임대인 이체 성공: paymentId={}, orderId={}, trxId={}",
        payment.getId(),
        payment.getOrderId(),
        item.getTransferTransactionId());
  }

  /** 이체 실패 — 임대인 미입금 상태이므로 즉시 대응 알림을 보낸다. 금액·계좌정보는 싣지 않는다. */
  private void applyTransferFailure(TransferRequest row, BigsWebhookRequest.Item item) {
    row.markFailed(item.getTransferTransactionId(), item.getDescription());
    Payment payment = row.getPayment();
    log.error(
        "임대인 이체 실패: paymentId={}, orderId={}, reason={}",
        payment.getId(),
        payment.getOrderId(),
        item.getDescription());
    try {
      alertNotifier.send(
          AlertChannel.PAYMENT,
          AlertLevel.CRITICAL,
          "임대인 이체 실패 — 빅스페이먼츠",
          "이체 실패로 임대인 미입금 상태. 계좌 확인 후 재등록 필요. 주문=" + payment.getOrderId(),
          Map.of(
              "orderId",
              payment.getOrderId(),
              "사유",
              item.getDescription() == null ? "-" : item.getDescription()),
          "bigs-transfer-fail:" + payment.getOrderId());
    } catch (Exception ignored) {
      // 알림 실패가 웹훅 처리를 바꾸면 안 된다.
    }
  }

  private static BigDecimal transferAmount(Contract contract) {
    BigDecimal rent = contract.getRentAmount() != null ? contract.getRentAmount() : BigDecimal.ZERO;
    BigDecimal management =
        contract.getManagementFee() != null ? contract.getManagementFee() : BigDecimal.ZERO;
    return rent.add(management);
  }

  private static String accountHolder(Contract contract) {
    String holder =
        contract.getLandlordDepositorName() != null
                && !contract.getLandlordDepositorName().isBlank()
            ? contract.getLandlordDepositorName()
            : contract.getLandlordName();
    return truncate(holder, ACCOUNT_HOLDER_MAX);
  }

  /** 임대인 통장 적요 — 계약서의 "입금 시 표시될 이름", 없으면 사용자 표시 이름·실명, 그것도 없으면 서비스명. */
  private static String receiverContent(Payment payment, Contract contract) {
    var user = payment.getUser();
    String name =
        contract.getTenantName() != null && !contract.getTenantName().isBlank()
            ? contract.getTenantName()
            : user == null
                ? null
                : (user.getDisplayName() != null && !user.getDisplayName().isBlank()
                    ? user.getDisplayName()
                    : user.getName());
    if (name == null || name.isBlank()) {
      return MERCHANT_NAME;
    }
    return truncate(name, RECEIVER_CONTENT_MAX);
  }

  private static String truncate(String value, int max) {
    if (value == null) {
      return null;
    }
    return value.length() <= max ? value : value.substring(0, max);
  }
}
