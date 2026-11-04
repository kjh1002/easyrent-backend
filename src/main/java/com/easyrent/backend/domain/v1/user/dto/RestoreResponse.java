package com.easyrent.backend.domain.v1.user.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class RestoreResponse {

  private String message;
  private RestoreUserDto user;

  @Builder
  public RestoreResponse(String message, RestoreUserDto user) {
    this.message = message;
    this.user = user;
  }

  @Getter
  @Setter
  @NoArgsConstructor
  @AllArgsConstructor
  @Builder
  public static class RestoreUserDto {
    private Long id;
    private String email;
    private String name;

    @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
    private LocalDateTime restoredAt;
  }
}
