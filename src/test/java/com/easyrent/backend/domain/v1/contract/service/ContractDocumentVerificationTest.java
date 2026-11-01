package com.easyrent.backend.domain.v1.contract.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class ContractDocumentVerificationTest {

  private static Contract contract(
      boolean corporate, boolean extended, boolean lease, boolean business, boolean extension) {
    Contract c = mock(Contract.class);
    when(c.getIsCorporate()).thenReturn(corporate);
    when(c.getIsExtended()).thenReturn(extended);
    when(c.isLeaseVerified()).thenReturn(lease);
    when(c.isBusinessVerified()).thenReturn(business);
    when(c.isExtensionVerified()).thenReturn(extension);
    return c;
  }

  @Test
  @DisplayName("법인 임대인은 임대차계약서·사업자등록증 둘 다 통과해야 완료, 일반은 계약서만")
  void allDocumentsVerified() {
    assertThat(ContractService.allDocumentsVerified(contract(false, false, true, false, false)))
        .isTrue();
    assertThat(ContractService.allDocumentsVerified(contract(true, false, true, false, false)))
        .isFalse();
    assertThat(ContractService.allDocumentsVerified(contract(true, false, false, true, false)))
        .isFalse();
    assertThat(ContractService.allDocumentsVerified(contract(true, false, true, true, false)))
        .isTrue();
    assertThat(ContractService.allDocumentsVerified(contract(false, true, true, false, false)))
        .isFalse();
    assertThat(ContractService.allDocumentsVerified(contract(true, true, true, true, true)))
        .isTrue();
  }
}
