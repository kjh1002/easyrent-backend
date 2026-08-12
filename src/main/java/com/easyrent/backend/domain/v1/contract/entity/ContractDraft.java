package com.easyrent.backend.domain.v1.contract.entity;

import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.global.common.BaseTimeEntity;
import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;

/** 계약 작성 임시저장 (Draft) 엔티티 사용자가 월세 계약 등록 중 작성한 내용을 임시 저장 */
@Entity
@Table(name = "contract_drafts")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ContractDraft extends BaseTimeEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.IDENTITY)
  private Long id;

  @ManyToOne(fetch = FetchType.LAZY)
  @JoinColumn(name = "user_id", nullable = false)
  private User user;

  /** 현재 작성 중인 단계 (0~4) */
  @Column(nullable = false)
  private Integer currentStep;

  /** 1단계 데이터 (JSON) */
  @Column(columnDefinition = "TEXT")
  private String firstData;

  /** 2단계 데이터 (JSON) */
  @Column(columnDefinition = "TEXT")
  private String secondData;

  /** 3단계 데이터 (JSON) */
  @Column(columnDefinition = "TEXT")
  private String thirdData;

  /** 4단계 데이터 (JSON) */
  @Column(columnDefinition = "TEXT")
  private String fourthData;

  /** 5단계 데이터 (JSON) */
  @Column(columnDefinition = "TEXT")
  private String fifthData;

  @Builder
  public ContractDraft(
      User user,
      Integer currentStep,
      String firstData,
      String secondData,
      String thirdData,
      String fourthData,
      String fifthData) {
    this.user = user;
    this.currentStep = currentStep != null ? currentStep : 0;
    this.firstData = firstData;
    this.secondData = secondData;
    this.thirdData = thirdData;
    this.fourthData = fourthData;
    this.fifthData = fifthData;
  }

  public void updateStep(Integer step, String stepData) {
    this.currentStep = step;
    switch (step) {
      case 0:
        this.firstData = stepData;
        break;
      case 1:
        this.secondData = stepData;
        break;
      case 2:
        this.thirdData = stepData;
        break;
      case 3:
        this.fourthData = stepData;
        break;
      case 4:
        this.fifthData = stepData;
        break;
    }
  }
}
