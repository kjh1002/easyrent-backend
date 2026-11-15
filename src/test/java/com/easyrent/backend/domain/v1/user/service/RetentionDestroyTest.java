package com.easyrent.backend.domain.v1.user.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.payment.repository.PaymentRepository;
import com.easyrent.backend.global.util.OciUtil;
import java.time.LocalDateTime;
import java.util.List;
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
class RetentionDestroyTest {

  @Mock ContractRepository contractRepository;
  @Mock PaymentRepository paymentRepository;
  @Mock OciUtil ociUtil;
  @InjectMocks PrivacyPurgeService service;

  private Contract contract(Long id, String fileUrl) {
    Contract c = mock(Contract.class, Answers.CALLS_REAL_METHODS);
    when(c.getId()).thenReturn(id);
    c.setLandlordName("김임대");
    c.setLandlordAccountNumber("enc");
    c.setPropertyAddress("서울시 어딘가 1");
    c.setContractFileUrl(fileUrl);
    return c;
  }

  @Test
  @DisplayName("보존 기간 만료 계약은 파일 삭제 후 식별 정보 파기, 파일 삭제 실패 건은 그대로 두고 다음 실행에서 재시도")
  void destroysOnlyWhenFilesDeleted() {
    Contract ok = contract(1L, "ok-url");
    Contract stuck = contract(2L, "stuck-url");
    Payment payment = mock(Payment.class, Answers.CALLS_REAL_METHODS);
    payment.setCardNumber("1234-****");
    when(contractRepository.findRetentionExpired(any(), any(), any()))
        .thenReturn(List.of(ok, stuck));
    when(paymentRepository.findByContractId(1L)).thenReturn(List.of(payment));
    when(paymentRepository.findByContractId(2L)).thenReturn(List.of());
    when(ociUtil.deleteObject(any())).thenReturn(true);
    when(ociUtil.deleteObject("stuck-url")).thenReturn(false);

    LocalDateTime now = LocalDateTime.now();
    int destroyed = service.destroyRetentionExpired(now.minusYears(5), now.minusDays(30), 500);

    assertThat(destroyed).isEqualTo(1);
    assertThat(ok.getPiiDestroyedAt()).isNotNull();
    assertThat(ok.getLandlordAccountNumber()).isNull();
    assertThat(ok.getContractFileUrl()).isNull();
    assertThat(ok.getLandlordName()).isEqualTo("파기");
    assertThat(payment.getCardNumber()).isNull();
    assertThat(stuck.getPiiDestroyedAt()).isNull();
    assertThat(stuck.getLandlordName()).isEqualTo("김임대");
  }
}
