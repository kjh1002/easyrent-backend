package com.easyrent.backend.global.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.easyrent.backend.global.exception.CustomException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.encrypt.Encryptors;

@Tag("unit")
class EncryptionServiceTest {

  private static final String KEY = "current-key";
  private static final String OLD_KEY = "old-key";
  private static final String SALT = "a1b2c3d4e5f60718";
  private static final String ACCOUNT = "110123456789";

  private static EncryptionService service(String previousKey) {
    return new EncryptionService(Encryptors.delux(KEY, SALT), KEY, SALT, previousKey, 2);
  }

  @Test
  @DisplayName("GCM 으로 암호화하고, 예전 CBC 데이터와 이전 키 데이터도 복호화한다")
  void encryptsWithGcmAndReadsLegacyData() {
    EncryptionService service = service(OLD_KEY);

    String encrypted = service.encrypt(ACCOUNT);
    assertThat(encrypted).hasSize((16 + ACCOUNT.length() + 16) * 2);
    assertThat(service.decrypt(encrypted)).isEqualTo(ACCOUNT);

    assertThat(service.decrypt(Encryptors.text(KEY, SALT).encrypt(ACCOUNT))).isEqualTo(ACCOUNT);
    assertThat(service.decrypt(Encryptors.text(OLD_KEY, SALT).encrypt(ACCOUNT))).isEqualTo(ACCOUNT);
    assertThat(service.decrypt(Encryptors.delux(OLD_KEY, SALT).encrypt(ACCOUNT)))
        .isEqualTo(ACCOUNT);
  }

  @Test
  @DisplayName("변조된 암호문과 모르는 키의 암호문은 복호화하지 않는다")
  void rejectsTamperedOrForeignCiphertext() {
    EncryptionService service = service("");

    String encrypted = service.encrypt(ACCOUNT);
    char last = encrypted.charAt(encrypted.length() - 1);
    String tampered = encrypted.substring(0, encrypted.length() - 1) + (last == '0' ? '1' : '0');

    assertThatThrownBy(() -> service.decrypt(tampered)).isInstanceOf(CustomException.class);
    assertThatThrownBy(() -> service.decrypt(Encryptors.delux(OLD_KEY, SALT).encrypt(ACCOUNT)))
        .isInstanceOf(CustomException.class);
  }
}
