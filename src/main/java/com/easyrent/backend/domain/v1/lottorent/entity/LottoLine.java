package com.easyrent.backend.domain.v1.lottorent.entity;

import com.easyrent.backend.global.common.BaseTimeEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 한 회차에 속하는 한 줄(6개 번호 + 보너스). liked=true 면 사용자가 저장한 상태. */
@Entity
@Table(name = "lotto_line")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LottoLine extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "round_id", nullable = false)
  private LottoRound round;

  @Column(name = "line_index", nullable = false)
  private int lineIndex;

  /** 1~45 중 6개를 오름차순 정렬한 콤마 문자열. 예: "3,5,11,22,33,40" */
  @Column(name = "numbers", nullable = false, length = 32)
  private String numbers;

  @Column(name = "bonus", nullable = false)
  private int bonus;

  @Column(name = "liked", nullable = false)
  private boolean liked;

  @Builder
  public LottoLine(int lineIndex, String numbers, int bonus, boolean liked) {
    this.lineIndex = lineIndex;
    this.numbers = numbers;
    this.bonus = bonus;
    this.liked = liked;
  }

  void attachRound(LottoRound round) {
    this.round = round;
  }

  public void setLiked(boolean liked) {
    this.liked = liked;
  }
}
