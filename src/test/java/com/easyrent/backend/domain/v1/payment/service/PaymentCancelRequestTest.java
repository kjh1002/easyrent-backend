package com.easyrent.backend.domain.v1.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.payment.client.DanalPaymentClient;
import com.easyrent.backend.domain.v1.payment.dto.response.PaymentCancelResponse;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.payment.entity.Payment.PaymentStatus;
import com.easyrent.backend.domain.v1.payment.repository.PaymentRepository;
import com.easyrent.backend.domain.v1.payment.repository.RefundRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@Tag("unit")
@ExtendWith(MockitoExtension.class)
class PaymentCancelRequestTest {

  @Mock PaymentRepository paymentRepository;
  @Mock RefundRepository refundRepository;
  @Mock TransferService transferService;
  @Mock DanalPaymentClient danalPaymentClient;
  @InjectMocks PaymentService paymentService;

  private Payment payment(boolean preSettlement) {
    Payment p = mock(Payment.class, Answers.CALLS_REAL_METHODS);
    p.setStatus(PaymentStatus.COMPLETED);
    p.setPgTransactionId("TID1");
    p.setOrderId("ORD1");
    p.setPreSettlement(preSettlement);
    p.setDueDate(LocalDate.now().plusDays(10));
    when(paymentRepository.findByIdAndUserId(1L, 1L)).thenReturn(Optional.of(p));
    return p;
  }

  @Test
  @DisplayName("다날이 취소를 거절하면 오류 대신 '취소 요청 접수'로 보류 — 결제는 유지, 재요청은 다날 재호출 없이 같은 안내")
  void danalRejectBecomesPending() {
    Payment p = payment(false);
    doThrow(new CustomException(ErrorCode.PG_CANCEL_FAILED))
        .when(danalPaymentClient)
        .cancel(any(), anyBoolean());

    PaymentCancelResponse res = paymentService.cancel(1L, 1L);

    assertThat(res.isPending()).isTrue();
    assertThat(res.getMessage()).isEqualTo(PaymentService.CANCEL_REQUESTED_MESSAGE);
    assertThat(p.isCancelPending()).isTrue();
    assertThat(p.getStatus()).isEqualTo(PaymentStatus.COMPLETED);
    assertThat(p.getCancelledAt()).isNull();
    verify(refundRepository, never()).save(any());

    assertThat(paymentService.cancel(1L, 1L).isPending()).isTrue();
    verify(danalPaymentClient, times(1)).cancel(any(), anyBoolean());
  }

  @Test
  @DisplayName("선정산 건은 취소 불가 — 다날을 호출하지도, 취소 요청으로 보류하지도 않는다")
  void preSettlementNeverCancelable() {
    Payment p = payment(true);

    assertThatThrownBy(() -> paymentService.cancel(1L, 1L))
        .extracting("errorCode")
        .isEqualTo(ErrorCode.PAYMENT_NOT_CANCELABLE);
    assertThat(p.isCancelPending()).isFalse();
    verify(danalPaymentClient, never()).cancel(any(), anyBoolean());
  }
}
