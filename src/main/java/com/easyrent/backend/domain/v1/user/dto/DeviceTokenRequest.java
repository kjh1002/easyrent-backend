package com.easyrent.backend.domain.v1.user.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class DeviceTokenRequest {

  @NotBlank(message = "deviceToken은 필수입니다.")
  private String deviceToken;

  @Builder
  public DeviceTokenRequest(String deviceToken) {
    this.deviceToken = deviceToken;
  }
}
