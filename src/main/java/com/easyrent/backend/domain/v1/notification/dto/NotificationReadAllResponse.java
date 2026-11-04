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
public class NotificationReadAllResponse {

  private String message;

  @JsonProperty("readCount")
  private int readCount;

  @JsonProperty("readAt")
  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime readAt;

  @Builder
  public NotificationReadAllResponse(String message, int readCount, LocalDateTime readAt) {
    this.message = message;
    this.readCount = readCount;
    this.readAt = readAt;
  }
}
