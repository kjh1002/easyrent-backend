package com.easyrent.backend.domain.v1.user.entity;

import com.easyrent.backend.domain.v1.user.service.PhoneHmacService;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;

/**
 * users.phone_hmac 자동 계산 — 가입·번호 변경·탈퇴·복구 등 phone/deleted 를 바꾸는 모든 경로를 한 곳에서 처리한다. 미탈퇴 회원만 값을 가지므로
 * UNIQUE 제약이 "활성 번호는 한 계정만"을 뜻한다.
 *
 * <p>Hibernate 가 직접 생성하는 리스너라 Spring 주입 대신 PhoneHmacService 가 기동 시 자신을 등록한다. 등록 전(JPA 슬라이스 테스트 등)에는
 * 계산을 건너뛴다.
 */
public class UserPhoneHmacListener {

  private static volatile PhoneHmacService phoneHmacService;

  /** users.phone_hmac UNIQUE 위반인지 — 다른 무결성 오류를 번호 중복으로 안내하지 않도록 제약 이름으로 구분. */
  public static boolean isDuplicatePhone(
      org.springframework.dao.DataIntegrityViolationException e) {
    String message = e.getMostSpecificCause().getMessage();
    return message != null && message.toLowerCase().contains("uk_users_phone_hmac");
  }

  public static void register(PhoneHmacService service) {
    phoneHmacService = service;
  }

  @PrePersist
  void onInsert(User user) {
    sync(user);
  }

  /** 번호·탈퇴 상태가 바뀐 경우에만 다시 계산 — 과거 중복 번호라 backfill 에서 비워 둔 회원이 로그인 등 무관한 갱신만으로 UNIQUE 오류가 나지 않게. */
  @PreUpdate
  void onUpdate(User user) {
    if (user.phoneStateChanged()) {
      sync(user);
    }
  }

  private void sync(User user) {
    PhoneHmacService service = phoneHmacService;
    if (service == null) {
      return;
    }
    boolean active = !Boolean.TRUE.equals(user.getDeleted());
    String phone = user.getPhone();
    user.setPhoneHmac(active && phone != null && !phone.isBlank() ? service.hmac(phone) : null);
  }
}
