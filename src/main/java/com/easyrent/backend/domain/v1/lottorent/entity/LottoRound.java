package com.easyrent.backend.domain.v1.lottorent.entity;

import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.global.common.BaseTimeEntity;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 사용자가 한 번 "AI 번호 생성"한 결과를 묶는 회차 단위. */
@Entity
@Table(name = "lotto_round")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LottoRound extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  @Column(name = "generated_at", nullable = false)
  private LocalDateTime generatedAt;

  @OneToMany(mappedBy = "round", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<LottoLine> lines = new ArrayList<>();

  @Builder
  public LottoRound(User user, LocalDateTime generatedAt) {
    this.user = user;
    this.generatedAt = generatedAt;
  }

  public void addLine(LottoLine line) {
    this.lines.add(line);
    line.attachRound(this);
  }
}
