package com.easyrent.backend.domain.v1.contract.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.contract.dto.request.UpdateContractRequest;
import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.contract.repository.ContractFileVersionRepository;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.domain.v1.notification.alimtalk.AlimTalkService;
import com.easyrent.backend.domain.v1.notification.service.NotificationService;
import com.easyrent.backend.domain.v1.payment.repository.PaymentRepository;
import com.easyrent.backend.domain.v1.payment.service.PreSettlementService;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.global.alert.AlertNotifier;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.service.EncryptionService;
import com.easyrent.backend.global.util.OciUtil;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.test.util.ReflectionTestUtils;

@Tag("unit")
class ContractUpdateLockTest {

  @ParameterizedTest(name = "{0} 상태에서는 어떤 필드도 수정 불가")
  @EnumSource(
      value = ContractStatus.class,
      names = {"SCHEDULED", "TRANSFERRING", "PAID"})
  @DisplayName("송금 대기·송금 중·송금 완료(다음 날 복귀 전) 상태에는 계약 수정 전체 차단")
  void updateLockedWhilePaymentCycleActive(ContractStatus status) {
    ContractRepository contracts = mock(ContractRepository.class);
    ContractService service =
        new ContractService(
            contracts,
            mock(ContractFileVersionRepository.class),
            mock(UserRepository.class),
            mock(PaymentRepository.class),
            mock(OciUtil.class),
            mock(EncryptionService.class),
            mock(AlertNotifier.class),
            mock(NotificationService.class),
            mock(AlimTalkService.class),
            mock(PreSettlementService.class));

    Contract contract = mock(Contract.class, org.mockito.Answers.CALLS_REAL_METHODS);
    ReflectionTestUtils.setField(contract, "status", status);
    ReflectionTestUtils.setField(contract, "tenantName", "before");
    when(contracts.findByIdAndUserIdAndDeletedFalse(1L, 7L)).thenReturn(Optional.of(contract));

    // 임대인 정보·금액이 아닌 필드(세입자명)만 바꿔도 거부되어야 한다
    UpdateContractRequest request = new UpdateContractRequest();
    request.setTenantName("after");

    assertThatThrownBy(() -> service.update(7L, 1L, request))
        .isInstanceOf(CustomException.class)
        .extracting(e -> ((CustomException) e).getErrorCode())
        .isEqualTo(ErrorCode.CONTRACT_PAYOUT_LOCKED);
    assertThat(contract.getTenantName()).isEqualTo("before");
  }

  @org.junit.jupiter.api.Test
  @DisplayName("송금 실패한 결제를 취소하기 전에는 계약 수정 차단, 취소 후에는 허용 단계로 넘어감")
  void updateBlockedUntilFailedPaymentCancelled() {
    ContractRepository contracts = mock(ContractRepository.class);
    PaymentRepository payments = mock(PaymentRepository.class);
    ContractService service =
        new ContractService(
            contracts,
            mock(ContractFileVersionRepository.class),
            mock(UserRepository.class),
            payments,
            mock(OciUtil.class),
            mock(EncryptionService.class),
            mock(AlertNotifier.class),
            mock(NotificationService.class),
            mock(AlimTalkService.class),
            mock(PreSettlementService.class));

    Contract contract = mock(Contract.class, org.mockito.Answers.CALLS_REAL_METHODS);
    ReflectionTestUtils.setField(contract, "id", 1L);
    ReflectionTestUtils.setField(contract, "status", ContractStatus.REGISTERED);
    ReflectionTestUtils.setField(contract, "payoutFixRequired", true);
    ReflectionTestUtils.setField(contract, "tenantName", "before");
    when(contracts.findByIdAndUserIdAndDeletedFalse(1L, 7L)).thenReturn(Optional.of(contract));
    when(payments.findUncancelledTransferFailedPaymentId(1L)).thenReturn(Optional.of(5L));

    UpdateContractRequest request = new UpdateContractRequest();
    request.setTenantName("after");

    assertThatThrownBy(() -> service.update(7L, 1L, request))
        .isInstanceOf(CustomException.class)
        .extracting(e -> ((CustomException) e).getErrorCode())
        .isEqualTo(ErrorCode.CONTRACT_PAYOUT_CANCEL_REQUIRED);
    assertThat(contract.getTenantName()).isEqualTo("before");

    // 취소(또는 취소 요청)를 마치면 이 차단은 풀린다.
    when(payments.findUncancelledTransferFailedPaymentId(1L)).thenReturn(Optional.empty());
    try {
      service.update(7L, 1L, request);
    } catch (CustomException e) {
      assertThat(e.getErrorCode()).isNotEqualTo(ErrorCode.CONTRACT_PAYOUT_CANCEL_REQUIRED);
    } catch (RuntimeException ignored) {
      // 목 객체로는 수정 이후 단계까지 완주하지 못한다 — 차단 지점을 지났는지만 본다.
    }
    assertThat(contract.getTenantName()).isEqualTo("after");
  }
}
