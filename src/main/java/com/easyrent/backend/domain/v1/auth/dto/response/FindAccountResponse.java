package com.easyrent.backend.domain.v1.auth.dto.response;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
public class FindAccountResponse {

  private Boolean exists;
  private String provider;
  private String email;
  private String message;

  @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss'+09:00'")
  private LocalDateTime createdAt;

  @Builder
  public FindAccountResponse(
      Boolean exists, String provider, String email, String message, LocalDateTime createdAt) {
    this.exists = exists;
    this.provider = provider;
    this.email = email;
    this.message = message;
    this.createdAt = createdAt;
  }
}
