package com.easyrent.backend.domain.v1.payment.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.easyrent.backend.domain.v1.holiday.repository.HolidayRepository;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class PreSettlementToggleTest {

  private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
  private final PreSettlementService service =
      new PreSettlementService(mock(HolidayRepository.class), jdbc);

  // 2026-11-16 은 월요일
  private static final LocalDate MON = LocalDate.of(2026, 11, 16);

  private void setting(List<String> value) {
    when(jdbc.queryForList(anyString(), eq(String.class), any(Object[].class))).thenReturn(value);
  }

  @Test
  void 꺼져_있으면_당일_결제는_선정산이_아니라_결제_불가다() {
    setting(List.of("false"));
    var info = service.evaluate(MON, MON);
    assertThat(info.applicable()).isFalse();
    assertThat(info.blocked()).isTrue();
  }

  @Test
  void 설정값이_없어도_꺼진_것으로_본다() {
    setting(List.of());
    assertThat(service.evaluate(MON, MON).blocked()).isTrue();
  }

  @Test
  void 켜져_있으면_기존대로_선정산을_적용한다() {
    setting(List.of("true"));
    var info = service.evaluate(MON, MON);
    assertThat(info.applicable()).isTrue();
    assertThat(info.blocked()).isFalse();
  }

  @Test
  void 꺼져_있으면_가장_이른_납부일은_다음_영업일이다() {
    setting(List.of("false"));
    // 금요일(11/20) 다음 영업일은 월요일(11/23)
    assertThat(service.earliestDueDate(LocalDate.of(2026, 11, 20)))
        .isEqualTo(LocalDate.of(2026, 11, 23));
    setting(List.of("true"));
    assertThat(service.earliestDueDate(MON)).isEqualTo(MON);
  }

  @Test
  void 영업일이_사이에_있는_일반_결제는_스위치와_무관하다() {
    setting(List.of("false"));
    var info = service.evaluate(MON, MON.plusDays(2));
    assertThat(info.applicable()).isFalse();
    assertThat(info.blocked()).isFalse();
  }
}
