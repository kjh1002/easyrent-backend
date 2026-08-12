package com.easyrent.backend.domain.v1.user.dto;

import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class NotificationSettingsUpdateResponse {

  private String message;
  private NotificationSettingsResponse settings;

  @Builder
  public NotificationSettingsUpdateResponse(String message, NotificationSettingsResponse settings) {
    this.message = message;
    this.settings = settings;
  }
}
