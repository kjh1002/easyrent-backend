package com.easyrent.backend.domain.v1.notification.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class NotificationReadResponse {

  private String message;

  @JsonProperty("notificationId")
  private Long notificationId;

  @JsonProperty("readAt")
  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime readAt;

  @Builder
  public NotificationReadResponse(String message, Long notificationId, LocalDateTime readAt) {
    this.message = message;
    this.notificationId = notificationId;
    this.readAt = readAt;
  }
}
