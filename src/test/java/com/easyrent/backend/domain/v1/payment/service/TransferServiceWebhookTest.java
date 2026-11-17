package com.easyrent.backend.domain.v1.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.notification.alimtalk.AlimTalkService;
import com.easyrent.backend.domain.v1.payment.client.BigsTransferClient;
import com.easyrent.backend.domain.v1.payment.dto.bigs.BigsWebhookAck;
import com.easyrent.backend.domain.v1.payment.dto.bigs.BigsWebhookRequest;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentStatus;
import com.easyrent.backend.domain.v1.payment.entity.TransferRequest;
import com.easyrent.backend.domain.v1.payment.entity.TransferRequest.TransferStatus;
import com.easyrent.backend.domain.v1.payment.repository.PaymentRepository;
import com.easyrent.backend.domain.v1.payment.repository.TransferRequestRepository;
import com.easyrent.backend.global.alert.AlertChannel;
import com.easyrent.backend.global.alert.AlertNotifier;
import com.easyrent.backend.global.service.EncryptionService;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * 빅스 이체 결과 웹훅 처리 규칙 테스트.
 *
 * <p>웹훅 응답 코드(S000/P001/R001)와 송금완료 전이·멱등 처리는 돈이 걸린 상태 전이라 값 단위로 고정한다. 빅스는 S000 이 아니면 실패로 기록하고
 * 재전송하므로, 코드가 어긋나면 이미 처리된 이체가 계속 재전송되거나 유실된다.
 *
 * <p>Spring 컨텍스트나 DB 가 필요 없는 Mockito 단위 테스트다.
 */
@Tag("unit")
class TransferServiceWebhookTest {

  private static final String REQUEST_ID = "770e8400-e29b-41d4-a716-446655440002";
  private static final String ORDER_ID = "ORDER-001";
  private static final String TRX_ID = "12f5-0dfb-e38b-0000-000000000001";

  private TransferRequestRepository transferRequestRepository;
  private BigsTransferClient bigsTransferClient;
  private AlertNotifier alertNotifier;
  private AlimTalkService alimTalkService;
  private TransferService transferService;

  private Payment payment;
  private Contract contract;

  @BeforeEach
  void setUp() {
    transferRequestRepository = mock(TransferRequestRepository.class);
    bigsTransferClient = mock(BigsTransferClient.class);
    alertNotifier = mock(AlertNotifier.class);
    alimTalkService = mock(AlimTalkService.class);
    transferService =
        new TransferService(
            mock(PaymentRepository.class),
            transferRequestRepository,
            bigsTransferClient,
            mock(EncryptionService.class),
            alertNotifier,
            mock(ReferralRewardService.class),
            alimTalkService);

    payment = mock(Payment.class);
    contract = mock(Contract.class);
    when(payment.getContract()).thenReturn(contract);
    when(payment.getOrderId()).thenReturn(ORDER_ID);
  }

  private TransferRequest registeredRow() {
    return TransferRequest.builder()
        .payment(payment)
        .bigsRequestId(REQUEST_ID)
        .clientNote(ORDER_ID)
        .amount(new BigDecimal("500000"))
        .bankCode("004")
        .build();
  }

  private BigsWebhookRequest webhook(String status, String clientNote) {
    BigsWebhookRequest request = new BigsWebhookRequest();
    request.setRequestId(REQUEST_ID);
    BigsWebhookRequest.Item item = new BigsWebhookRequest.Item();
    item.setStatus(status);
    item.setTransferTransactionId(TRX_ID);
    item.setClientNote(clientNote);
    item.setDescription("성공");
    request.setData(List.of(item));
    return request;
  }

  @Test
  @DisplayName("requestId/data 가 없으면 P001")
  void paramErrorWhenMissingFields() {
    assertThat(transferService.handleWebhook(null).getCode())
        .isEqualTo(BigsWebhookAck.CODE_PARAM_ERROR);

    BigsWebhookRequest empty = new BigsWebhookRequest();
    empty.setRequestId(REQUEST_ID);
    assertThat(transferService.handleWebhook(empty).getCode())
        .isEqualTo(BigsWebhookAck.CODE_PARAM_ERROR);
  }

  @Test
  @DisplayName("모르는 requestId 는 R001")
  void requestIdErrorWhenUnknown() {
    when(transferRequestRepository.findByBigsRequestId(REQUEST_ID)).thenReturn(List.of());

    BigsWebhookAck ack = transferService.handleWebhook(webhook("success", ORDER_ID));

    assertThat(ack.getCode()).isEqualTo(BigsWebhookAck.CODE_REQUEST_ID_ERROR);
  }

  @Test
  @DisplayName("clientNote 가 하나도 매칭되지 않으면 P001")
  void paramErrorWhenNoClientNoteMatches() {
    when(transferRequestRepository.findByBigsRequestId(REQUEST_ID))
        .thenReturn(List.of(registeredRow()));

    BigsWebhookAck ack = transferService.handleWebhook(webhook("success", "OTHER-ORDER"));

    assertThat(ack.getCode()).isEqualTo(BigsWebhookAck.CODE_PARAM_ERROR);
  }

  @Test
  @DisplayName("이체 성공 웹훅 — 송금완료 전이 + 확인증/거래ID 첨부 + row SUCCESS + S000")
  void successWebhookMarksTransferredAndAttachesReceipt() {
    TransferRequest row = registeredRow();
    when(transferRequestRepository.findByBigsRequestId(REQUEST_ID)).thenReturn(List.of(row));
    when(payment.getStatus()).thenReturn(PaymentStatus.COMPLETED);
    when(payment.getTransferredAt()).thenReturn(null);
    when(payment.getCancelledAt()).thenReturn(null);
    when(contract.getStatus()).thenReturn(ContractStatus.TRANSFERRING);
    when(bigsTransferClient.isInquiryConfigured()).thenReturn(true);
    when(bigsTransferClient.getCertificateUrl(TRX_ID)).thenReturn("https://cert.example/1");

    BigsWebhookAck ack = transferService.handleWebhook(webhook("success", ORDER_ID));

    assertThat(ack.getCode()).isEqualTo(BigsWebhookAck.CODE_SUCCESS);
    assertThat(row.getStatus()).isEqualTo(TransferStatus.SUCCESS);
    assertThat(row.getTransferTransactionId()).isEqualTo(TRX_ID);
    assertThat(row.getCertificateUrl()).isEqualTo("https://cert.example/1");
    verify(payment).setTransferredAt(any());
    verify(contract).setStatus(ContractStatus.PAID);
    verify(alimTalkService).sendTransferComplete(payment);
    verify(payment).attachTransferReceipt("https://cert.example/1", TRX_ID);
  }

  @Test
  @DisplayName("예약이체 웹훅이 사이클 스케줄러보다 먼저 와도(계약 SCHEDULED) 송금완료 전이한다")
  void successWebhookTransitionsFromScheduled() {
    TransferRequest row = registeredRow();
    when(transferRequestRepository.findByBigsRequestId(REQUEST_ID)).thenReturn(List.of(row));
    when(payment.getStatus()).thenReturn(PaymentStatus.COMPLETED);
    when(contract.getStatus()).thenReturn(ContractStatus.SCHEDULED);

    BigsWebhookAck ack = transferService.handleWebhook(webhook("success", ORDER_ID));

    assertThat(ack.getCode()).isEqualTo(BigsWebhookAck.CODE_SUCCESS);
    verify(payment).setTransferredAt(any());
    verify(contract).setStatus(ContractStatus.PAID);
  }

  @Test
  @DisplayName("확인증 조회 실패는 웹훅 처리를 깨지 않는다 — 전이는 그대로 수행")
  void certificateFailureDoesNotBreakWebhook() {
    TransferRequest row = registeredRow();
    when(transferRequestRepository.findByBigsRequestId(REQUEST_ID)).thenReturn(List.of(row));
    when(payment.getStatus()).thenReturn(PaymentStatus.COMPLETED);
    when(contract.getStatus()).thenReturn(ContractStatus.TRANSFERRING);
    when(bigsTransferClient.isInquiryConfigured()).thenReturn(true);
    when(bigsTransferClient.getCertificateUrl(TRX_ID)).thenThrow(new RuntimeException("timeout"));

    BigsWebhookAck ack = transferService.handleWebhook(webhook("success", ORDER_ID));

    assertThat(ack.getCode()).isEqualTo(BigsWebhookAck.CODE_SUCCESS);
    assertThat(row.getStatus()).isEqualTo(TransferStatus.SUCCESS);
    verify(payment).setTransferredAt(any());
    verify(payment).attachTransferReceipt(null, TRX_ID);
  }

  @Test
  @DisplayName("이미 어드민이 수동 송금완료한 결제 — 전이는 건드리지 않고 증빙만 기록")
  void alreadyTransferredPaymentIsNotMutated() {
    TransferRequest row = registeredRow();
    when(transferRequestRepository.findByBigsRequestId(REQUEST_ID)).thenReturn(List.of(row));
    when(payment.getStatus()).thenReturn(PaymentStatus.COMPLETED);
    when(payment.getTransferredAt()).thenReturn(java.time.LocalDateTime.now());
    when(contract.getStatus()).thenReturn(ContractStatus.PAID);

    BigsWebhookAck ack = transferService.handleWebhook(webhook("success", ORDER_ID));

    assertThat(ack.getCode()).isEqualTo(BigsWebhookAck.CODE_SUCCESS);
    assertThat(row.getStatus()).isEqualTo(TransferStatus.SUCCESS);
    verify(payment, never()).setTransferredAt(any());
    verify(alimTalkService, never()).sendTransferComplete(any());
    verify(contract, never()).setStatus(any());
    verify(payment).attachTransferReceipt(null, TRX_ID);
  }

  @Test
  @DisplayName("웹훅 재전송 멱등 — 이미 확정된 row 는 다시 처리하지 않고 S000")
  void retransmittedWebhookIsIdempotent() {
    TransferRequest row = registeredRow();
    row.markSuccess(TRX_ID);
    when(transferRequestRepository.findByBigsRequestId(REQUEST_ID)).thenReturn(List.of(row));

    BigsWebhookAck ack = transferService.handleWebhook(webhook("success", ORDER_ID));

    assertThat(ack.getCode()).isEqualTo(BigsWebhookAck.CODE_SUCCESS);
    verify(payment, never()).setTransferredAt(any());
    verify(payment, never()).attachTransferReceipt(anyString(), anyString());
  }

  @Test
  @DisplayName("이체 실패 웹훅 — row FAILED + 사유 기록 + 즉시 대응 알림 + S000")
  void failWebhookMarksFailedAndAlerts() {
    TransferRequest row = registeredRow();
    when(transferRequestRepository.findByBigsRequestId(REQUEST_ID)).thenReturn(List.of(row));

    BigsWebhookRequest request = webhook("fail", ORDER_ID);
    request.getData().get(0).setDescription("올바르지 않은 계좌번호");

    BigsWebhookAck ack = transferService.handleWebhook(request);

    assertThat(ack.getCode()).isEqualTo(BigsWebhookAck.CODE_SUCCESS);
    assertThat(row.getStatus()).isEqualTo(TransferStatus.FAILED);
    assertThat(row.getFailReason()).isEqualTo("올바르지 않은 계좌번호");
    verify(payment, never()).setTransferredAt(any());
    verify(alertNotifier)
        .send(eq(AlertChannel.PAYMENT), any(), anyString(), anyString(), any(), anyString());
  }
}
