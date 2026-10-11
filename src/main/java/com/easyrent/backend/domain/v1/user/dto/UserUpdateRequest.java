package com.easyrent.backend.domain.v1.user.dto;

import java.time.LocalDate;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
public class UserUpdateRequest {

  private String name;
  private String displayName; // 통장 표시 이름
  private String email;
  private String phone;
  private String verifyToken; // 휴대폰 번호 변경 시 필수 (SMS 인증 결과)
  private LocalDate birth;

  @Builder
  public UserUpdateRequest(
      String name, String displayName, String email, String phone, LocalDate birth) {
    this.name = name;
    this.displayName = displayName;
    this.email = email;
    this.phone = phone;
    this.birth = birth;
  }
}
