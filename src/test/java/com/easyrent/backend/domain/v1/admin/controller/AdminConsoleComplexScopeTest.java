package com.easyrent.backend.domain.v1.admin.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.admin.dto.AdminConsoleContractResponse;
import com.easyrent.backend.domain.v1.admin.entity.AdminAccount;
import com.easyrent.backend.domain.v1.admin.repository.AdminAccountRepository;
import com.easyrent.backend.domain.v1.admin.repository.ComplexRepository;
import com.easyrent.backend.domain.v1.admin.service.AdminConsoleService;
import com.easyrent.backend.domain.v1.admin.service.AdminContractService;
import com.easyrent.backend.domain.v1.admin.service.AdminLogService;
import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.payment.repository.PaymentRepository;
import com.easyrent.backend.domain.v1.payment.repository.TransferRequestRepository;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.global.security.AdminPrincipal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class AdminConsoleComplexScopeTest {

  private final UserRepository users = mock(UserRepository.class);
  private final ContractRepository contracts = mock(ContractRepository.class);
  private final PaymentRepository payments = mock(PaymentRepository.class);
  private final AdminConsoleService console = mock(AdminConsoleService.class);
  private final AdminAccountRepository accounts = mock(AdminAccountRepository.class);
  private final AdminConsoleController controller =
      new AdminConsoleController(
          users,
          contracts,
          payments,
          mock(TransferRequestRepository.class),
          console,
          accounts,
          mock(ComplexRepository.class),
          mock(AdminContractService.class),
          mock(AdminLogService.class));

  private User user(long id) {
    User u = mock(User.class);
    when(u.getId()).thenReturn(id);
    when(u.getSignupCompleted()).thenReturn(true);
    when(u.getMemberCode()).thenReturn("K" + id);
    return u;
  }

  private Contract contract(long id, User owner, Long complexId) {
    Contract c = mock(Contract.class);
    when(c.getId()).thenReturn(id);
    when(c.getUser()).thenReturn(owner);
    when(c.getComplexId()).thenReturn(complexId);
    return c;
  }

  private void seed(Long viewerComplexId) {
    User inComplex = user(1);
    User otherComplex = user(2);
    User noContract = user(3);
    Contract mine = contract(10, inComplex, 5L);
    Contract theirs = contract(20, otherComplex, 6L);
    Contract personal = contract(30, otherComplex, null);
    Payment theirPayment = mock(Payment.class);
    when(theirPayment.getContract()).thenReturn(theirs);
    AdminAccount viewer = mock(AdminAccount.class);
    when(viewer.getComplexId()).thenReturn(viewerComplexId);
    when(accounts.findById(7L)).thenReturn(Optional.of(viewer));
    when(users.findAll()).thenReturn(List.of(inComplex, otherComplex, noContract));
    when(contracts.findAll()).thenReturn(List.of(mine, theirs, personal));
    when(payments.findAll()).thenReturn(List.of(theirPayment));
    when(console.listContracts())
        .thenReturn(
            List.of(
                AdminConsoleContractResponse.builder().id("C00000010").complexId(5L).build(),
                AdminConsoleContractResponse.builder().id("C00000020").complexId(6L).build(),
                AdminConsoleContractResponse.builder().id("C00000030").build()));
  }

  private Map<String, Object> bootstrapAsViewer() {
    return controller.bootstrap(
        new AdminPrincipal(7L, "v", "VIEWER", Instant.now(), Instant.now()));
  }

  @Test
  @DisplayName("조회 전용 관리자는 담당 단지의 회원·계약·거래만 받는다")
  void viewerSeesOnlyOwnComplex() {
    seed(5L);

    Map<String, Object> body = bootstrapAsViewer();

    assertThat((List<?>) body.get("members")).hasSize(1);
    assertThat((List<?>) body.get("contracts")).extracting("id").containsExactly("C00000010");
    assertThat((List<?>) body.get("transactions")).isEmpty();
  }

  @Test
  @DisplayName("담당 단지가 없는 조회 전용 관리자는 아무것도 받지 못한다")
  void viewerWithoutComplexSeesNothing() {
    seed(null);

    Map<String, Object> body = bootstrapAsViewer();

    assertThat((List<?>) body.get("members")).isEmpty();
    assertThat((List<?>) body.get("contracts")).isEmpty();
    assertThat((List<?>) body.get("transactions")).isEmpty();
  }
}
