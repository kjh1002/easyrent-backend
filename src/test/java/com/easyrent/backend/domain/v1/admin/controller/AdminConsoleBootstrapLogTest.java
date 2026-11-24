package com.easyrent.backend.domain.v1.admin.controller;

import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.admin.entity.AdminLog;
import com.easyrent.backend.domain.v1.admin.repository.AdminAccountRepository;
import com.easyrent.backend.domain.v1.admin.repository.ComplexRepository;
import com.easyrent.backend.domain.v1.admin.service.AdminConsoleService;
import com.easyrent.backend.domain.v1.admin.service.AdminContractService;
import com.easyrent.backend.domain.v1.admin.service.AdminLogService;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.domain.v1.payment.repository.PaymentRepository;
import com.easyrent.backend.domain.v1.payment.repository.TransferRequestRepository;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.global.security.AdminPrincipal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class AdminConsoleBootstrapLogTest {

  @Test
  @DisplayName("부트스트랩 조회는 반환 건수와 함께 접속기록을 남기되 10분 안의 반복 호출은 1건만 남긴다")
  void bootstrapWritesOneLog() {
    UserRepository users = mock(UserRepository.class);
    AdminLogService adminLogs = mock(AdminLogService.class);
    AdminConsoleController controller =
        new AdminConsoleController(
            users,
            mock(ContractRepository.class),
            mock(PaymentRepository.class),
            mock(TransferRequestRepository.class),
            mock(AdminConsoleService.class),
            mock(AdminAccountRepository.class),
            mock(ComplexRepository.class),
            mock(AdminContractService.class),
            adminLogs);
    User member = mock(User.class);
    when(member.getSignupCompleted()).thenReturn(true);
    when(users.findAll()).thenReturn(List.of(member));

    controller.bootstrap(new AdminPrincipal(7L, "op", "OPERATOR", Instant.now(), Instant.now()));
    controller.bootstrap(new AdminPrincipal(7L, "op", "OPERATOR", Instant.now(), Instant.now()));

    verify(adminLogs, times(1))
        .log(eq(AdminLog.ActionType.CONSOLE_DATA_VIEW), contains("회원 1명, 거래 0건, 계약 0건"));
  }
}
