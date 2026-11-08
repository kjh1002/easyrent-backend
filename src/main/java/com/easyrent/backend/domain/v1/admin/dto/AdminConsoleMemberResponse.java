package com.easyrent.backend.domain.v1.admin.dto;

import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.entity.UserStatus;
import com.easyrent.backend.global.util.MaskingUtil;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import lombok.Builder;
import lombok.Getter;

/**
 * 어드민 SPA(figma.site 디자인)의 Member 인터페이스와 1:1 매핑.
 *
 * <pre>{ code, name, email, phone, status, joinDate, birthDate?, loginType?, withdrawalDate? }
 * </pre>
 *
 * <p>status 매핑: UserStatus.ACTIVE → "active", SUSPENDED → "suspended"(관리자 직권 정지), DORMANT →
 * "dormant"(미접속 자동 휴면), WITHDRAWN → "withdrawn". 정지와 휴면은 다른 개념이라 별도 값으로 노출한다.
 */
@Getter
@Builder
public class AdminConsoleMemberResponse {

  private static final DateTimeFormatter ISO_DATE = DateTimeFormatter.ISO_LOCAL_DATE;
  private static final DateTimeFormatter DATETIME =
      DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
  private static final DateTimeFormatter BIRTH_KR = DateTimeFormatter.ofPattern("yyyy년 M월 d일");

  private String code;
  private String name;
  private String email;
  private String phone;
  private String status; // active | suspended | withdrawn
  private String joinDate; // yyyy-MM-dd
  private String birthDate; // "1990년 3월 22일"
  private String loginType; // email | naver | kakao
  private String withdrawalDate; // "yyyy-MM-dd HH:mm:ss"
  private boolean marketingAgreed;

  public static AdminConsoleMemberResponse from(User u) {
    AdminConsoleMemberResponse r = withPii(u);
    r.email = u.getEmail() != null ? MaskingUtil.maskEmail(u.getEmail()) : null;
    r.phone = u.getPhone() != null ? MaskingUtil.maskPhone(u.getPhone()) : null;
    r.birthDate = u.getBirthDate() != null ? u.getBirthDate().getYear() + "년 **월 **일" : null;
    return r;
  }

  public static AdminConsoleMemberResponse withPii(User u) {
    return AdminConsoleMemberResponse.builder()
        .code(u.getMemberCode())
        .name(u.getName())
        .email(u.getEmail())
        .phone(u.getPhone())
        .status(mapStatus(u.getStatus(), u.getDeleted()))
        .joinDate(u.getCreatedAt() != null ? u.getCreatedAt().toLocalDate().format(ISO_DATE) : null)
        .birthDate(formatBirth(u.getBirthDate()))
        .loginType(u.getProvider() != null ? u.getProvider().toLowerCase() : null)
        .withdrawalDate(formatDateTime(u.getDeletedAt()))
        .marketingAgreed(Boolean.TRUE.equals(u.getNotificationMarketing()))
        .build();
  }

  private static String mapStatus(UserStatus status, Boolean deleted) {
    if (Boolean.TRUE.equals(deleted) || status == UserStatus.WITHDRAWN) return "withdrawn";
    if (status == UserStatus.SUSPENDED) return "suspended";
    if (status == UserStatus.DORMANT) return "dormant";
    return "active";
  }

  private static String formatBirth(LocalDate birth) {
    return birth != null ? birth.format(BIRTH_KR) : null;
  }

  private static String formatDateTime(LocalDateTime t) {
    return t != null ? t.format(DATETIME) : null;
  }
}
