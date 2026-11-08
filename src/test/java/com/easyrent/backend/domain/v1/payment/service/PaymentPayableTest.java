package com.easyrent.backend.domain.v1.payment.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class PaymentPayableTest {

  private static Contract contract(ContractStatus status) {
    Contract c = mock(Contract.class);
    when(c.getStatus()).thenReturn(status);
    return c;
  }

  @Test
  @DisplayName("검수 통과(REGISTERED)·사이클 완료(PAID) 계약만 결제 가능 — 반려(CANCELLED)·검수 중은 차단")
  void assertPayable() {
    assertThatCode(() -> PaymentService.assertPayable(contract(ContractStatus.REGISTERED)))
        .doesNotThrowAnyException();
    assertThatCode(() -> PaymentService.assertPayable(contract(ContractStatus.PAID)))
        .doesNotThrowAnyException();
    assertThatThrownBy(() -> PaymentService.assertPayable(contract(ContractStatus.CANCELLED)))
        .extracting("errorCode")
        .isEqualTo(ErrorCode.CONTRACT_NOT_PAYABLE);
    assertThatThrownBy(() -> PaymentService.assertPayable(contract(ContractStatus.REVIEW_PENDING)))
        .isInstanceOf(CustomException.class)
        .extracting("errorCode")
        .isEqualTo(ErrorCode.CONTRACT_NOT_VERIFIED);
    assertThatThrownBy(() -> PaymentService.assertPayable(contract(ContractStatus.SCHEDULED)))
        .extracting("errorCode")
        .isEqualTo(ErrorCode.PAYMENT_ALREADY_IN_PROGRESS);

    Contract fixRequired = contract(ContractStatus.REGISTERED);
    when(fixRequired.isPayoutFixRequired()).thenReturn(true);
    assertThatThrownBy(() -> PaymentService.assertPayable(fixRequired))
        .extracting("errorCode")
        .isEqualTo(ErrorCode.CONTRACT_PAYOUT_FIX_REQUIRED);
  }
}
