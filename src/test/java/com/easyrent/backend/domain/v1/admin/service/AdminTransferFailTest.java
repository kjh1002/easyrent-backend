package com.easyrent.backend.domain.v1.admin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.notification.alimtalk.AlimTalkService;
import com.easyrent.backend.domain.v1.notification.service.NotificationService;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.payment.repository.PaymentRepository;
import com.easyrent.backend.domain.v1.payment.service.PaymentService;
import com.easyrent.backend.domain.v1.payment.service.ReferralRewardService;
import com.easyrent.backend.domain.v1.payment.service.TransferService;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.util.OciUtil;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

@Tag("unit")
class AdminTransferFailTest {

  @Test
  @DisplayName("미송금 결제만 송금 실패 처리 — 환불(환불 알림톡 없이)·계약 결제 차단·사용자 알림")
  void failTransfer() {
    PaymentRepository payments = mock(PaymentRepository.class);
    AlimTalkService alimTalk = mock(AlimTalkService.class);
    NotificationService notifications = mock(NotificationService.class);
    PaymentService paymentService = mock(PaymentService.class);
    AdminPaymentService service =
        new AdminPaymentService(
            payments,
            mock(AdminLogService.class),
            mock(OciUtil.class),
            mock(TransferService.class),
            mock(ReferralRewardService.class),
            alimTalk,
            notifications,
            paymentService);

    Contract contract = mock(Contract.class);
    when(contract.getId()).thenReturn(10L);
    when(contract.getStatus()).thenReturn(Contract.ContractStatus.SCHEDULED);
    Payment payment = mock(Payment.class, org.mockito.Answers.CALLS_REAL_METHODS);
    ReflectionTestUtils.setField(payment, "status", Payment.PaymentStatus.COMPLETED);
    ReflectionTestUtils.setField(payment, "contract", contract);
    ReflectionTestUtils.setField(payment, "orderId", "ORDER-1");
    when(payments.findById(1L)).thenReturn(Optional.of(payment));

    service.failTransfer(1L, "계좌번호 오류");
    assertThat(payment.getTransferFailedAt()).isNotNull();
    assertThat(payment.getTransferFailReason()).isEqualTo("계좌번호 오류");
    verify(paymentService).adminForceCancel(eq(1L), anyString(), eq(false));
    verify(contract).setStatus(Contract.ContractStatus.REGISTERED);
    verify(contract).setPayoutFixRequired(true);
    verify(alimTalk).sendTransferFailed(payment);
    verify(notifications)
        .createAndSendNotification(any(), any(), anyString(), anyString(), eq(10L), eq("CONTRACT"));

    Payment sent = mock(Payment.class, org.mockito.Answers.CALLS_REAL_METHODS);
    ReflectionTestUtils.setField(sent, "status", Payment.PaymentStatus.COMPLETED);
    ReflectionTestUtils.setField(sent, "contract", contract);
    ReflectionTestUtils.setField(sent, "transferredAt", java.time.LocalDateTime.now());
    when(payments.findById(2L)).thenReturn(Optional.of(sent));
    assertThatThrownBy(() -> service.failTransfer(2L, "사유"))
        .isInstanceOf(CustomException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.PAYMENT_NOT_TRANSFERABLE);
    verify(alimTalk, never()).sendTransferFailed(sent);
    verify(paymentService, never()).adminForceCancel(eq(2L), anyString(), eq(false));
  }
}
