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
public class NotificationListResponse {

  private Long id;

  @JsonProperty("notificationType")
  private String notificationType;

  private String title;
  private String message;

  @JsonProperty("relatedId")
  private Long relatedId;

  @JsonProperty("relatedType")
  private String relatedType;

  @JsonProperty("isRead")
  private Boolean isRead;

  @JsonProperty("sentAt")
  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime sentAt;

  @Builder
  public NotificationListResponse(
      Long id,
      String notificationType,
      String title,
      String message,
      Long relatedId,
      String relatedType,
      Boolean isRead,
      LocalDateTime sentAt) {
    this.id = id;
    this.notificationType = notificationType;
    this.title = title;
    this.message = message;
    this.relatedId = relatedId;
    this.relatedType = relatedType;
    this.isRead = isRead;
    this.sentAt = sentAt;
  }
}
