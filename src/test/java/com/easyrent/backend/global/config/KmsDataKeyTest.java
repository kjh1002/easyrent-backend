package com.easyrent.backend.global.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.fail;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

@Tag("unit")
class KmsDataKeyTest {

  @Test
  @DisplayName("감싼 키가 없으면 한 번 만들어 저장하고, 있으면 저장된 것을 풀어 쓴다")
  void generatesOnceThenReuses() {
    AtomicReference<String> stored = new AtomicReference<>();
    AtomicInteger generated = new AtomicInteger();

    for (int i = 0; i < 2; i++) {
      String key =
          KmsDataKey.resolve(
              stored::get,
              wrapped -> stored.compareAndSet(null, wrapped),
              () -> "wrapped-" + generated.incrementAndGet(),
              wrapped -> "plain-of-" + wrapped);
      assertThat(key).isEqualTo("plain-of-wrapped-1");
    }
    assertThat(generated.get()).isEqualTo(1);
  }

  @Test
  @DisplayName("다른 서버가 먼저 저장했으면 그 키를 쓰고, 빈 키는 거부한다")
  void usesWinnerAndRejectsEmptyKey() {
    AtomicReference<String> stored = new AtomicReference<>();
    String key =
        KmsDataKey.resolve(
            stored::get, wrapped -> stored.set("wrapped-by-other"), () -> "mine", w -> "p-" + w);
    assertThat(key).isEqualTo("p-wrapped-by-other");

    assertThatThrownBy(() -> KmsDataKey.resolve(() -> "w", w -> {}, () -> "w", w -> ""))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  @DisplayName("일시적인 실패는 다시 시도해 넘기고, 계속 실패하면 마지막 예외를 던진다")
  void retriesTransientFailure() {
    AtomicInteger calls = new AtomicInteger();
    String key =
        KmsDataKey.withRetry(
            () -> {
              if (calls.incrementAndGet() < 3) {
                throw new IllegalStateException("unknown host");
              }
              return "key";
            },
            5,
            1L);
    assertThat(key).isEqualTo("key");
    assertThat(calls.get()).isEqualTo(3);

    assertThatThrownBy(
            () ->
                KmsDataKey.withRetry(
                    () -> {
                      throw new IllegalStateException("down");
                    },
                    2,
                    1L))
        .hasMessage("down");
  }

  @Test
  @DisplayName("사전 점검은 감싼 키를 풀어 보기만 하고, 키가 아직 없으면 통과하며, 풀지 못하면 실패한다")
  void verifyOnlyUnwraps() {
    assertThat(KmsDataKey.verify(() -> "wrapped", wrapped -> "plain")).contains("성공");
    assertThat(KmsDataKey.verify(() -> null, wrapped -> fail("풀기를 호출하면 안 된다"))).contains("없음");
    assertThatThrownBy(() -> KmsDataKey.verify(() -> "wrapped", wrapped -> ""))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(
            () ->
                KmsDataKey.verify(
                    () -> "wrapped",
                    wrapped -> {
                      throw new IllegalStateException("kms down");
                    }))
        .hasMessage("kms down");
  }
}
