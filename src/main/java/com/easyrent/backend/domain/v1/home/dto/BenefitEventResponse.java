package com.easyrent.backend.domain.v1.home.dto;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class BenefitEventResponse {
  private Long id;
  private String iconUrl;
  private String title;
  private String description;
  private String badge;
  private String link;
}
