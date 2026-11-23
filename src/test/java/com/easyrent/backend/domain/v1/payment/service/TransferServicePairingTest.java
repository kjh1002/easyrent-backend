package com.easyrent.backend.domain.v1.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.notification.alimtalk.AlimTalkService;
import com.easyrent.backend.domain.v1.payment.client.BigsTransferClient;
import com.easyrent.backend.domain.v1.payment.dto.bigs.BigsReservationItemsResponse;
import com.easyrent.backend.domain.v1.payment.dto.bigs.BigsResult;
import com.easyrent.backend.domain.v1.payment.dto.bigs.BigsTransferRegisterRequest;
import com.easyrent.backend.domain.v1.payment.dto.bigs.BigsTransferRegisterResponse;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.payment.entity.TransferRequest;
import com.easyrent.backend.domain.v1.payment.entity.TransferRequest.TransferStatus;
import com.easyrent.backend.domain.v1.payment.repository.PaymentRepository;
import com.easyrent.backend.domain.v1.payment.repository.TransferRequestRepository;
import com.easyrent.backend.global.alert.AlertNotifier;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.service.EncryptionService;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

/**
 * 다날↔빅스 페어링 규칙 테스트 — 결제 승인 시 예약이체 등록, 결제 취소 시 예약이체 선(先)취소.
 *
 * <p>취소 순서(빅스 먼저)와 실행 단계 예약의 취소 차단은 돈 방향이 걸린 규칙이라 값 단위로 고정한다: 빅스 취소가 막혔는데 다날만 취소되면 세입자는 환불받고 임대인에게도
 * 이체가 나가는 이중 지출이 된다.
 *
 * <p>Spring 컨텍스트나 DB 가 필요 없는 Mockito 단위 테스트다.
 */
@Tag("unit")
class TransferServicePairingTest {

  private static final String ORDER_ID = "ORDER-001";
  private static final String REQUEST_ID = "770e8400-e29b-41d4-a716-446655440002";

  private TransferRequestRepository transferRequestRepository;
  private BigsTransferClient bigsTransferClient;
  private EncryptionService encryptionService;
  private PaymentRepository paymentRepository;
  private final AlertNotifier alertNotifier = mock(AlertNotifier.class);
  private TransferService transferService;

  private Payment payment;
  private Contract contract;

  @BeforeEach
  void setUp() {
    transferRequestRepository = mock(TransferRequestRepository.class);
    bigsTransferClient = mock(BigsTransferClient.class);
    encryptionService = mock(EncryptionService.class);
    paymentRepository = mock(PaymentRepository.class);
    transferService =
        new TransferService(
            paymentRepository,
            transferRequestRepository,
            bigsTransferClient,
            encryptionService,
            alertNotifier,
            mock(ReferralRewardService.class),
            mock(AlimTalkService.class));
    ReflectionTestUtils.setField(transferService, "disbursementAccountId", 123L);
    ReflectionTestUtils.setField(transferService, "preSettlementDisbursementAccountId", 456L);
    ReflectionTestUtils.setField(transferService, "firmBankId", "");
    ReflectionTestUtils.setField(transferService, "bigsUserId", "user-1");
    ReflectionTestUtils.setField(transferService, "operatorsConfig", "김준혁:ta-1, 최선규:ta-2");
    when(bigsTransferClient.isTransferConfigured()).thenReturn(true);

    payment = mock(Payment.class);
    contract = mock(Contract.class);
    when(payment.getId()).thenReturn(1L);
    when(payment.getOrderId()).thenReturn(ORDER_ID);
    when(payment.getContract()).thenReturn(contract);
  }

  private TransferRequest registeredRow() {
    return TransferRequest.builder()
        .payment(payment)
        .bigsRequestId(REQUEST_ID)
        .clientNote(ORDER_ID)
        .amount(new BigDecimal("550000"))
        .bankCode("088")
        .build();
  }

  private BigsReservationItemsResponse reservationItems(String status) {
    BigsResult ok = new BigsResult();
    ok.setCode(200);
    BigsReservationItemsResponse.Item item = new BigsReservationItemsResponse.Item();
    item.setId(8076L);
    item.setClientNote(ORDER_ID);
    item.setStatus(status);
    BigsReservationItemsResponse.Payload payload = new BigsReservationItemsResponse.Payload();
    payload.setRequestId(REQUEST_ID);
    payload.setItems(List.of(item));
    BigsReservationItemsResponse response = new BigsReservationItemsResponse();
    response.setResult(ok);
    response.setPayload(payload);
    return response;
  }

  // ── 등록 페어링 (결제 승인 시) ────────────────────────────────────────────

  private void stubReservedRegistration() {
    when(contract.getLandlordBankName()).thenReturn("신한은행");
    when(contract.getLandlordAccountNumber()).thenReturn("enc");
    when(encryptionService.decrypt("enc")).thenReturn("110-1234-56789");
    when(contract.getRentAmount()).thenReturn(new BigDecimal("500000"));
    when(contract.getManagementFee()).thenReturn(new BigDecimal("50000"));
    when(payment.getBaseAmount()).thenReturn(new BigDecimal("550000"));
    when(contract.getLandlordDepositorName()).thenReturn("홍길동");
    when(contract.getNextPaymentDate()).thenReturn(LocalDate.of(2026, 9, 15));
    when(contract.getTenantName()).thenReturn("월세입금명");

    BigsTransferRegisterResponse response = new BigsTransferRegisterResponse();
    BigsResult ok = new BigsResult();
    ok.setCode(200);
    BigsTransferRegisterResponse.Payload payload = new BigsTransferRegisterResponse.Payload();
    payload.setRequestId(REQUEST_ID);
    payload.setCount(1);
    response.setResult(ok);
    response.setPayload(payload);
    when(bigsTransferClient.registerReservedTransfers(any())).thenReturn(response);
    when(transferRequestRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
  }

  @Test
  void failGeneralForPayment_marksGeneralRowFailedSoReservationCancelSkipsIt() {
    TransferRequest general = registeredRow();
    when(transferRequestRepository.findByPaymentIdOrderByIdDesc(1L)).thenReturn(List.of(general));

    assertThat(transferService.failGeneralForPayment(1L, "계좌번호 오류")).isEqualTo(1);
    assertThat(general.getStatus()).isEqualTo(TransferStatus.FAILED);
    assertThat(general.getFailReason()).isEqualTo("계좌번호 오류");
    assertThat(transferService.cancelReservedForPayment(payment)).isFalse();
    verify(bigsTransferClient, never()).listReservationItems(anyString());
  }

  @Test
  void releaseForPayment_cancelsOnlyGeneralRegistrations() {
    TransferRequest general = registeredRow();
    TransferRequest reserved =
        TransferRequest.builder()
            .payment(payment)
            .bigsRequestId(REQUEST_ID)
            .clientNote(ORDER_ID)
            .amount(new BigDecimal("550000"))
            .bankCode("088")
            .reservedTransferAt(LocalDate.of(2026, 9, 15).atTime(9, 0))
            .build();
    when(transferRequestRepository.findByPaymentIdOrderByIdDesc(1L))
        .thenReturn(List.of(general, reserved));

    assertThat(transferService.releaseForPayment(1L)).isEqualTo(1);
    assertThat(general.getStatus()).isEqualTo(TransferStatus.CANCELED);
    assertThat(reserved.getStatus()).isEqualTo(TransferStatus.REGISTERED);

    when(transferRequestRepository.findByPaymentIdOrderByIdDesc(1L)).thenReturn(List.of(reserved));
    assertThatThrownBy(() -> transferService.releaseForPayment(1L))
        .isInstanceOf(CustomException.class)
        .hasFieldOrPropertyWithValue("errorCode", ErrorCode.TRANSFER_NOT_RELEASABLE);
  }

  @Test
  void registerReservedForPayment_usesFirmBankInsteadOfAccountWhenConfigured() {
    ReflectionTestUtils.setField(transferService, "firmBankId", "firm-1");
    stubReservedRegistration();

    transferService.registerReservedForPayment(payment);

    ArgumentCaptor<BigsTransferRegisterRequest> captor =
        ArgumentCaptor.forClass(BigsTransferRegisterRequest.class);
    verify(bigsTransferClient).registerReservedTransfers(captor.capture());
    assertThat(captor.getValue().getFirmBankId()).isEqualTo("firm-1");
    assertThat(captor.getValue().getDisbursementAccountId()).isNull();
  }

  @Test
  void registerForPayment_sendsSelectedOperatorUserId() {
    stubReservedRegistration();
    BigsTransferRegisterResponse response = bigsTransferClient.registerReservedTransfers(null);
    when(bigsTransferClient.registerTransfers(any())).thenReturn(response);
    when(paymentRepository.findById(1L)).thenReturn(java.util.Optional.of(payment));
    when(payment.getStatus()).thenReturn(Payment.PaymentStatus.COMPLETED);
    when(contract.getStatus()).thenReturn(Contract.ContractStatus.TRANSFERRING);

    transferService.registerForPayment(1L, "최선규");

    ArgumentCaptor<BigsTransferRegisterRequest> captor =
        ArgumentCaptor.forClass(BigsTransferRegisterRequest.class);
    verify(bigsTransferClient).registerTransfers(captor.capture());
    assertThat(captor.getValue().getUserId()).isEqualTo("ta-2");
    assertThat(transferService.operatorNames()).containsExactly("김준혁", "최선규");
  }

  @Test
  void registerForPayment_alertsOperatorsToExecute() {
    stubReservedRegistration();
    when(bigsTransferClient.registerTransfers(any()))
        .thenAnswer(inv -> bigsTransferClient.registerReservedTransfers(inv.getArgument(0)));
    when(paymentRepository.findById(1L)).thenReturn(java.util.Optional.of(payment));
    when(payment.getStatus()).thenReturn(Payment.PaymentStatus.COMPLETED);
    when(contract.getStatus()).thenReturn(Contract.ContractStatus.TRANSFERRING);

    transferService.registerForPayment(1L, null);

    verify(alertNotifier).send(any(), any(), anyString(), anyString(), any(), anyString());
  }

  @Test
  void registerForPayment_rejectsUnknownOperator() {
    assertThatThrownBy(() -> transferService.registerForPayment(1L, "모르는사람"))
        .isInstanceOf(CustomException.class)
        .extracting(e -> ((CustomException) e).getErrorCode())
        .isEqualTo(ErrorCode.TRANSFER_OPERATOR_UNKNOWN);
  }

  @Test
  void registerReservedForPayment_usesPreSettlementAccount() {
    stubReservedRegistration();
    when(payment.isPreSettlement()).thenReturn(true);

    transferService.registerReservedForPayment(payment);

    ArgumentCaptor<BigsTransferRegisterRequest> captor =
        ArgumentCaptor.forClass(BigsTransferRegisterRequest.class);
    verify(bigsTransferClient).registerReservedTransfers(captor.capture());
    assertThat(captor.getValue().getDisbursementAccountId()).isEqualTo(456L);
  }

  @Test
  @DisplayName("결제 승인 시 예약이체 등록 — 송금일 09:00, 금액=월세+관리비, clientNote=orderId")
  void registerReservedForPayment_buildsReservedRequest() {
    stubReservedRegistration();

    TransferRequest saved = transferService.registerReservedForPayment(payment);

    ArgumentCaptor<BigsTransferRegisterRequest> captor =
        ArgumentCaptor.forClass(BigsTransferRegisterRequest.class);
    verify(bigsTransferClient).registerReservedTransfers(captor.capture());
    BigsTransferRegisterRequest sent = captor.getValue();
    assertThat(sent.getDisbursementAccountId()).isEqualTo(123L);
    assertThat(sent.getUserId()).isEqualTo("user-1");
    assertThat(sent.getTransfers()).hasSize(1);
    assertThat(sent.getTransfers().get(0).getReservedTransferAt()).isEqualTo("2026-09-15T09:00:00");
    assertThat(sent.getTransfers().get(0).getAmount()).isEqualByComparingTo("550000");
    assertThat(sent.getTransfers().get(0).getBankCode()).isEqualTo("088");
    assertThat(sent.getTransfers().get(0).getAccountNumber()).isEqualTo("110123456789");
    assertThat(sent.getTransfers().get(0).getClientNote()).isEqualTo(ORDER_ID);
    assertThat(sent.getTransfers().get(0).getReceiverContent()).isEqualTo("월세입금명");

    assertThat(saved.getBigsRequestId()).isEqualTo(REQUEST_ID);
    assertThat(saved.getReservedTransferAt()).isEqualTo(LocalDate.of(2026, 9, 15).atTime(9, 0));
  }

  @Test
  @DisplayName("결제 후 계약 월세를 부풀리면 결제 금액(baseAmount)과 달라 이체 등록 거부")
  void registerReservedForPayment_rejectsInflatedContractAmount() {
    when(contract.getLandlordBankName()).thenReturn("신한은행");
    when(contract.getLandlordAccountNumber()).thenReturn("enc");
    when(encryptionService.decrypt("enc")).thenReturn("110-1234-56789");
    when(contract.getRentAmount()).thenReturn(new BigDecimal("50000000"));
    when(contract.getManagementFee()).thenReturn(BigDecimal.ZERO);
    when(contract.getNextPaymentDate()).thenReturn(LocalDate.of(2026, 9, 15));
    when(payment.getBaseAmount()).thenReturn(new BigDecimal("100000"));

    assertThatThrownBy(() -> transferService.registerReservedForPayment(payment))
        .isInstanceOf(CustomException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.TRANSFER_REGISTER_FAILED);
    verify(bigsTransferClient, never()).registerReservedTransfers(any());
  }

  @Test
  @DisplayName("복수이체 양식은 송금 대기·송금 중 미송금 결제만, 최대 10건")
  void buildManualTransferItems_guards() {
    assertThatThrownBy(
            () ->
                transferService.buildManualTransferItems(
                    List.of(1L, 2L, 3L, 4L, 5L, 6L, 7L, 8L, 9L, 10L, 11L)))
        .isInstanceOf(CustomException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.INVALID_INPUT);

    when(paymentRepository.findAllById(List.of(1L))).thenReturn(List.of(payment));
    when(payment.getStatus()).thenReturn(Payment.PaymentStatus.COMPLETED);
    when(contract.getStatus()).thenReturn(Contract.ContractStatus.REGISTERED);
    assertThatThrownBy(() -> transferService.buildManualTransferItems(List.of(1L)))
        .isInstanceOf(CustomException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.PAYMENT_NOT_TRANSFERABLE);

    when(contract.getStatus()).thenReturn(Contract.ContractStatus.TRANSFERRING);
    when(contract.getLandlordBankName()).thenReturn("신한은행");
    when(contract.getLandlordAccountNumber()).thenReturn("enc");
    when(encryptionService.decrypt("enc")).thenReturn("110-1234-56789");
    when(contract.getRentAmount()).thenReturn(new BigDecimal("500000"));
    when(contract.getManagementFee()).thenReturn(new BigDecimal("50000"));
    when(payment.getBaseAmount()).thenReturn(new BigDecimal("550000"));
    when(contract.getLandlordDepositorName()).thenReturn("홍길동");

    var items = transferService.buildManualTransferItems(List.of(1L, 1L));
    assertThat(items).hasSize(1);
    assertThat(items.get(0).getBankCode()).isEqualTo("088");
    assertThat(items.get(0).getAccountNumber()).isEqualTo("110123456789");
    assertThat(items.get(0).getAccountHolder()).isEqualTo("홍길동");
    assertThat(items.get(0).getAmount()).isEqualByComparingTo("550000");
    assertThat(items.get(0).getClientNote()).isEqualTo(ORDER_ID);
  }

  @Test
  @DisplayName("이미 대기/성공 이체가 있으면 중복 등록 차단")
  void registerReservedForPayment_blocksDuplicate() {
    when(transferRequestRepository.existsByPaymentIdAndStatusIn(anyLong(), anyList()))
        .thenReturn(true);

    assertThatThrownBy(() -> transferService.registerReservedForPayment(payment))
        .isInstanceOf(CustomException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.TRANSFER_ALREADY_REQUESTED);
  }

  // ── 취소 페어링 (결제 취소 시) ────────────────────────────────────────────

  @Test
  @DisplayName("활성 예약이 없으면 no-op(false) — 빅스 미사용 결제는 기존 취소 흐름 그대로")
  void cancelReservedForPayment_noActiveReservation() {
    when(transferRequestRepository.findByPaymentIdOrderByIdDesc(1L)).thenReturn(List.of());

    assertThat(transferService.cancelReservedForPayment(payment)).isFalse();
    verify(bigsTransferClient, never()).listReservationItems(anyString());
  }

  @Test
  @DisplayName("RESERVE 예약은 취소하고 row 를 CANCELED 로 마킹한다(true)")
  void cancelReservedForPayment_cancelsReserveItem() {
    TransferRequest row = registeredRow();
    when(transferRequestRepository.findByPaymentIdOrderByIdDesc(1L)).thenReturn(List.of(row));
    when(bigsTransferClient.listReservationItems(REQUEST_ID))
        .thenReturn(reservationItems("RESERVE"));

    assertThat(transferService.cancelReservedForPayment(payment)).isTrue();

    verify(bigsTransferClient).cancelReservationItems(REQUEST_ID, List.of(8076L));
    assertThat(row.getStatus()).isEqualTo(TransferStatus.CANCELED);
  }

  @Test
  @DisplayName("빅스에서 이미 CANCELED 인 항목은 멱등 처리 — 취소 API 재호출 없이 true")
  void cancelReservedForPayment_idempotentWhenAlreadyCanceled() {
    TransferRequest row = registeredRow();
    when(transferRequestRepository.findByPaymentIdOrderByIdDesc(1L)).thenReturn(List.of(row));
    when(bigsTransferClient.listReservationItems(REQUEST_ID))
        .thenReturn(reservationItems("CANCELED"));

    assertThat(transferService.cancelReservedForPayment(payment)).isTrue();

    verify(bigsTransferClient, never()).cancelReservationItems(anyString(), anyList());
    assertThat(row.getStatus()).isEqualTo(TransferStatus.CANCELED);
  }

  @Test
  @DisplayName("실행 단계(RESERVE_SENT 등) 예약은 취소 불가 — 예외로 결제 취소 전체를 중단한다")
  void cancelReservedForPayment_blocksWhenAlreadyExecuting() {
    TransferRequest row = registeredRow();
    when(transferRequestRepository.findByPaymentIdOrderByIdDesc(1L)).thenReturn(List.of(row));
    when(bigsTransferClient.listReservationItems(REQUEST_ID))
        .thenReturn(reservationItems("RESERVE_SENT"));

    assertThatThrownBy(() -> transferService.cancelReservedForPayment(payment))
        .isInstanceOf(CustomException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.TRANSFER_CANCEL_FAILED);
    assertThat(row.getStatus()).isEqualTo(TransferStatus.REGISTERED);
  }

  @Test
  @DisplayName("활성 예약이 있는데 연동 설정이 빠져 있으면 취소 진행 불가 — 다날만 취소되는 이중 지출 방지")
  void cancelReservedForPayment_blocksWhenNotConfigured() {
    when(bigsTransferClient.isTransferConfigured()).thenReturn(false);
    when(transferRequestRepository.findByPaymentIdOrderByIdDesc(1L))
        .thenReturn(List.of(registeredRow()));

    assertThatThrownBy(() -> transferService.cancelReservedForPayment(payment))
        .isInstanceOf(CustomException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.TRANSFER_NOT_CONFIGURED);
  }
}
