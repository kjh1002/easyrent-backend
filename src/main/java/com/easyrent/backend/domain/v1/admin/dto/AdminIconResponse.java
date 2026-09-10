package com.easyrent.backend.domain.v1.admin.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** 혜택 카드용 아이콘 선택 옵션 */
@Getter
@Setter
@NoArgsConstructor
public class AdminIconResponse {

  /** 아이콘 파일명 (예: heart-icon.svg) */
  private String name;

  /** 전체 URL (예: https://easyrent.example.com/ad/heart-icon.svg) */
  private String url;

  /** 표시용 라벨 (예: 하트) */
  private String label;

  @Builder
  public AdminIconResponse(String name, String url, String label) {
    this.name = name;
    this.url = url;
    this.label = label;
  }
}
