package com.easyrent.backend.domain.v1.holiday.entity;

import com.easyrent.backend.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 관공서 공휴일 1건. 영업일 판정(선정산)에 사용. 외부 특일정보 API 동기화로 채운다. */
@Entity
@Table(name = "holidays")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Holiday extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @Column(nullable = false, unique = true, name = "holiday_date")
  private LocalDate date;

  @Column(length = 100, name = "name")
  private String name;

  @Builder
  public Holiday(LocalDate date, String name) {
    this.date = date;
    this.name = name;
  }
}
