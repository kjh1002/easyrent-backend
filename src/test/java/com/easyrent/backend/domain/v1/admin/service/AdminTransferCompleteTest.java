package com.easyrent.backend.domain.v1.admin.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

@Tag("unit")
class AdminTransferCompleteTest {

  @Test
  @DisplayName("어드민 송금 완료 처리 — 송금 완료 표시·계약 PAID 전이·사용자 송금완료 알림톡(C1)")
  void completeTransfer() {
    PaymentRepository payments = mock(PaymentRepository.class);
    AlimTalkService alimTalk = mock(AlimTalkService.class);
    AdminPaymentService service =
        new AdminPaymentService(
            payments,
            mock(AdminLogService.class),
            mock(OciUtil.class),
            mock(TransferService.class),
            mock(ReferralRewardService.class),
            alimTalk,
            mock(NotificationService.class),
            mock(PaymentService.class));

    Contract contract = mock(Contract.class);
    when(contract.getId()).thenReturn(10L);
    when(contract.getStatus()).thenReturn(Contract.ContractStatus.TRANSFERRING);
    Payment payment = mock(Payment.class, org.mockito.Answers.CALLS_REAL_METHODS);
    ReflectionTestUtils.setField(payment, "status", Payment.PaymentStatus.COMPLETED);
    ReflectionTestUtils.setField(payment, "contract", contract);
    ReflectionTestUtils.setField(payment, "orderId", "ORDER-1");
    when(payments.findById(1L)).thenReturn(Optional.of(payment));

    service.completeTransfer(1L);
    assertThat(payment.getTransferredAt()).isNotNull();
    verify(contract).setStatus(Contract.ContractStatus.PAID);
    verify(alimTalk).sendTransferComplete(payment);

    Payment already = mock(Payment.class, org.mockito.Answers.CALLS_REAL_METHODS);
    ReflectionTestUtils.setField(already, "status", Payment.PaymentStatus.COMPLETED);
    ReflectionTestUtils.setField(already, "contract", contract);
    ReflectionTestUtils.setField(already, "transferredAt", LocalDateTime.now());
    when(payments.findById(2L)).thenReturn(Optional.of(already));
    assertThatThrownBy(() -> service.completeTransfer(2L))
        .isInstanceOf(CustomException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.PAYMENT_NOT_TRANSFERABLE);
    verify(alimTalk, never()).sendTransferComplete(already);
  }
}
