package com.easyrent.backend.domain.v1.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.domain.v1.coupon.repository.UserCouponRepository;
import com.easyrent.backend.domain.v1.payment.repository.PaymentRepository;
import com.easyrent.backend.domain.v1.payment.repository.RefundRepository;
import com.easyrent.backend.domain.v1.user.dto.WithdrawalRequest;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.entity.WithdrawalLog;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.domain.v1.user.repository.WithdrawalLogRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

@Tag("unit")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class WithdrawalServiceTest {

  @Mock UserRepository userRepository;
  @Mock ContractRepository contractRepository;
  @Mock PaymentRepository paymentRepository;
  @Mock RefundRepository refundRepository;
  @Mock WithdrawalLogRepository withdrawalLogRepository;
  @Mock UserCouponRepository userCouponRepository;
  @Mock PhoneHmacService phoneHmacService;
  @InjectMocks WithdrawalService withdrawalService;

  @Test
  @DisplayName("탈퇴하면 회원 정보는 마스킹하고, 탈퇴 로그에는 원본 없이 전화번호 해시만 남긴다")
  void withdrawKeepsNoOriginalPii() {
    User user = User.builder().build();
    user.setName("홍길동");
    user.setPhone("01012345678");
    user.setEmail("hong@example.com");
    user.setPointBalance(0);
    when(userRepository.findByIdAndDeletedFalse(anyLong())).thenReturn(Optional.of(user));
    when(contractRepository.findByUserIdAndStatusInAndDeletedFalse(anyLong(), any()))
        .thenReturn(List.of());
    when(paymentRepository.findByUserIdAndStatus(anyLong(), any())).thenReturn(List.of());
    when(refundRepository.findByUser_IdAndStatusIn(anyLong(), any())).thenReturn(List.of());
    when(phoneHmacService.hmac("01012345678")).thenReturn("hmac-value");

    WithdrawalRequest request = new WithdrawalRequest();
    request.setReason("테스트");
    withdrawalService.withdraw(1L, request);

    ArgumentCaptor<WithdrawalLog> saved = ArgumentCaptor.forClass(WithdrawalLog.class);
    verify(withdrawalLogRepository).save(saved.capture());
    assertThat(saved.getValue().getPhone()).isNull();
    assertThat(saved.getValue().getEmail()).isNull();
    assertThat(saved.getValue().getName()).isNull();
    assertThat(saved.getValue().getPhoneHmac()).isEqualTo("hmac-value");
    assertThat(user.getName()).isEqualTo("탈퇴회원");
    assertThat(user.getPhone()).doesNotContain("12345678");
    assertThat(user.getEmail()).isNotEqualTo("hong@example.com");
  }
}
