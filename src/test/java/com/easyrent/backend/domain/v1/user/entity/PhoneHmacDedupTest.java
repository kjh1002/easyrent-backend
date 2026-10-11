package com.easyrent.backend.domain.v1.user.entity;

import static org.assertj.core.api.Assertions.assertThat;

import com.easyrent.backend.domain.v1.user.service.PhoneHmacService;
import java.sql.SQLIntegrityConstraintViolationException;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

/** 휴대폰 HMAC 기반 중복가입 방지의 핵심 규칙. */
@Tag("unit")
class PhoneHmacDedupTest {

  private static final String JWT = "jwt-secret-for-test-0123456789abcdef";

  @Test
  void dedicatedKeyIsUsedAndLegacyKeyStillMatchesOldRecords() {
    PhoneHmacService legacyOnly = new PhoneHmacService("", JWT);
    PhoneHmacService dedicated = new PhoneHmacService("dedicated-key-0123456789", JWT);

    String oldRecord = legacyOnly.hmac("010-1234-5678"); // 키 분리 전 탈퇴 로그
    assertThat(dedicated.hmac("01012345678")).isNotEqualTo(oldRecord);
    assertThat(dedicated.lookupHmacs("01012345678"))
        .containsExactly(dedicated.hmac("01012345678"), oldRecord);
    assertThat(legacyOnly.lookupHmacs("01012345678")).containsExactly(oldRecord);
  }

  @Test
  void listenerKeepsHmacOnlyForActiveUsers() {
    new PhoneHmacService("dedicated-key-0123456789", JWT); // 리스너 등록
    UserPhoneHmacListener listener = new UserPhoneHmacListener();
    User user = User.builder().email("a@b.c").provider("KAKAO").providerId("1").build();
    user.setPhone("01012345678");

    listener.onInsert(user);
    assertThat(user.getPhoneHmac()).isNotNull();

    user.setDeleted(true); // 탈퇴 → 번호 반납
    listener.onUpdate(user);
    assertThat(user.getPhoneHmac()).isNull();
  }

  @Test
  void unrelatedUpdateDoesNotRecomputeHmac() {
    // 과거 중복 번호라 backfill 에서 비워 둔 회원 — 로그인 등 무관한 갱신에선 계산하지 않아야 UNIQUE 오류가 안 난다
    new PhoneHmacService("dedicated-key-0123456789", JWT);
    UserPhoneHmacListener listener = new UserPhoneHmacListener();
    User user = User.builder().email("a@b.c").provider("KAKAO").providerId("1").build();
    user.setPhone("01012345678");
    user.rememberPhoneState(); // DB 에서 로드된 상태

    listener.onUpdate(user);
    assertThat(user.getPhoneHmac()).isNull();
  }

  @Test
  void onlyPhoneConstraintViolationMapsToDuplicatePhone() {
    var phone =
        new DataIntegrityViolationException(
            "x",
            new SQLIntegrityConstraintViolationException(
                "Duplicate entry for key 'uk_users_phone_hmac'"));
    var other =
        new DataIntegrityViolationException(
            "x",
            new SQLIntegrityConstraintViolationException(
                "Duplicate entry for key 'uk_users_referral_code'"));
    assertThat(UserPhoneHmacListener.isDuplicatePhone(phone)).isTrue();
    assertThat(UserPhoneHmacListener.isDuplicatePhone(other)).isFalse();
  }
}
