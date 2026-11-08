package com.easyrent.backend.domain.v1.admin.dto;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.user.entity.User;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class AdminConsoleMemberMaskingTest {

  @Test
  @DisplayName("목록 응답은 이메일·전화·생년월일을 마스킹하고, 열람용 응답만 전체 값을 담는다")
  void masksListButNotReveal() {
    User user = mock(User.class);
    when(user.getMemberCode()).thenReturn("Ku1zJG");
    when(user.getName()).thenReturn("김준혁");
    when(user.getEmail()).thenReturn("tester1133@kakao.com");
    when(user.getPhone()).thenReturn("01012345678");
    when(user.getBirthDate()).thenReturn(LocalDate.of(2000, 3, 22));

    AdminConsoleMemberResponse list = AdminConsoleMemberResponse.from(user);
    assertThat(list.getPhone()).doesNotContain("12345678");
    assertThat(list.getEmail()).doesNotContain("tester1133");
    assertThat(list.getBirthDate()).isEqualTo("2000년 **월 **일");
    assertThat(list.getName()).isEqualTo("김준혁");

    AdminConsoleMemberResponse full = AdminConsoleMemberResponse.withPii(user);
    assertThat(full.getPhone()).isEqualTo("01012345678");
    assertThat(full.getEmail()).isEqualTo("tester1133@kakao.com");
    assertThat(full.getBirthDate()).isEqualTo("2000년 3월 22일");
  }
}
