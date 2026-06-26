package com.zette.backend.domain.v1.notification.alimtalk;

import com.zette.backend.global.config.AsyncConfig;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

/**
 * 알림톡을 트랜잭션 밖에서 비동기로 전송하기 위한 래퍼.
 *
 * <p>{@code @Async} 는 self-invocation 에서 동작하지 않으므로 {@link AlimTalkService} 와 별도 빈으로 분리한다. 호출은 반드시
 * 트랜잭션 커밋 이후에 이루어져야 한다 (AlimTalkService 참조).
 */
@Component
@RequiredArgsConstructor
public class AlimTalkAsyncSender {

  private final AlimTalkSender alimTalkSender;

  @Async(AsyncConfig.ALIMTALK_EXECUTOR)
  public void sendAsync(
      String phone, AlimTalkType type, Map<String, String> variables, String fallbackText) {
    alimTalkSender.send(phone, type, variables, fallbackText);
  }
}
