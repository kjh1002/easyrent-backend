package com.easyrent.backend.domain.v1.holiday.repository;

import com.easyrent.backend.domain.v1.holiday.entity.Holiday;
import java.time.LocalDate;
import org.springframework.data.jpa.repository.JpaRepository;

public interface HolidayRepository extends JpaRepository<Holiday, Long> {

  boolean existsByDate(LocalDate date);
}
