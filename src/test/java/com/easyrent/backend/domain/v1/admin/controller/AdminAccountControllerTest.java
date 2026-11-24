package com.easyrent.backend.domain.v1.admin.controller;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.admin.service.AdminAuthService;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.security.AdminPrincipal;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class AdminAccountControllerTest {

  private final AdminAuthService service = mock(AdminAuthService.class);
  private final AdminAccountController controller =
      new AdminAccountController(
          service,
          org.mockito.Mockito.mock(
              com.easyrent.backend.domain.v1.admin.repository.ComplexRepository.class));

  @Test
  void 자기_계정은_끄거나_권한을_바꿀_수_없다() {
    AdminPrincipal me = mock(AdminPrincipal.class);
    when(me.getId()).thenReturn(1L);
    var enabled = new AdminAccountController.EnabledRequest();
    var role = new AdminAccountController.RoleRequest();
    ReflectionTestUtils.setField(role, "role", "VIEWER");

    assertThatThrownBy(() -> controller.setEnabled(me, 1L, enabled))
        .isInstanceOf(CustomException.class);
    assertThatThrownBy(() -> controller.updateRole(me, 1L, role))
        .isInstanceOf(CustomException.class);
    verifyNoInteractions(service);
  }

  @Test
  void 여덟_자_미만_비밀번호는_거절한다() {
    var req = new AdminAccountController.ResetPasswordRequest();
    ReflectionTestUtils.setField(req, "newPassword", "short");

    assertThatThrownBy(() -> controller.resetPassword(2L, req)).isInstanceOf(CustomException.class);
    verifyNoInteractions(service);
  }
}
