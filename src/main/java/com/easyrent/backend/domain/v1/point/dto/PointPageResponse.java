package com.easyrent.backend.domain.v1.point.dto;

import java.util.List;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class PointPageResponse {

  private Integer balance;
  private List<PointListResponse> points;
  private int totalPages;
  private long totalElements;
  private int currentPage;

  @Builder
  public PointPageResponse(
      Integer balance,
      List<PointListResponse> points,
      int totalPages,
      long totalElements,
      int currentPage) {
    this.balance = balance;
    this.points = points;
    this.totalPages = totalPages;
    this.totalElements = totalElements;
    this.currentPage = currentPage;
  }
}
