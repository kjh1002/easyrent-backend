package com.easyrent.backend.domain.v1.holiday.service;

import com.easyrent.backend.domain.v1.holiday.client.HolidayApiClient;
import com.easyrent.backend.domain.v1.holiday.client.HolidayApiClient.HolidayItem;
import com.easyrent.backend.domain.v1.holiday.entity.Holiday;
import com.easyrent.backend.domain.v1.holiday.repository.HolidayRepository;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 공휴일 데이터 동기화. 외부 특일정보 API → DB. 이미 저장된 날짜는 건너뛴다(멱등). */
@Slf4j
@Service
@RequiredArgsConstructor
public class HolidaySyncService {

  private final HolidayApiClient holidayApiClient;
  private final HolidayRepository holidayRepository;

  /** 올해와 내년 공휴일 동기화. 선정산 판정은 길어야 한 달 앞을 보므로 2년치면 충분. */
  public void syncUpcoming() {
    int year = LocalDate.now().getYear();
    syncYear(year);
    syncYear(year + 1);
  }

  /** 해당 연도 공휴일을 조회해 DB에 없는 날짜만 삽입. */
  @Transactional
  public int syncYear(int year) {
    List<HolidayItem> items = holidayApiClient.fetchHolidays(year);
    int inserted = 0;
    for (HolidayItem item : items) {
      if (!holidayRepository.existsByDate(item.date())) {
        holidayRepository.save(Holiday.builder().date(item.date()).name(item.name()).build());
        inserted++;
      }
    }
    if (inserted > 0) {
      log.info("공휴일 동기화 {}년: {}건 신규 저장", year, inserted);
    }
    return inserted;
  }
}
