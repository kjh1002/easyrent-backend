package com.easyrent.backend.domain.v1.user.service;

import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import java.util.Collection;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * FCM device_token 라이프사이클 관리.
 *
 * <p>FCM이 UNREGISTERED / INVALID_ARGUMENT / SENDER_ID_MISMATCH로 응답한 사용자의 토큰을 즉시 정리한다. 이렇게 하면 다음 알림
 * 발송 시 sendBatchPushNotification 단계에서 사전 필터링되어 FCM 호출 자체가 절약된다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class UserDeviceTokenService {

  private final UserRepository userRepository;

  /**
   * 주어진 사용자들의 device_token을 NULL로 일괄 업데이트한다.
   *
   * @param userIds 정리할 사용자 ID
   * @return 영향받은 행 수
   */
  @Transactional
  public int clearDeviceTokens(Collection<Long> userIds) {
    if (userIds == null || userIds.isEmpty()) {
      return 0;
    }
    int updated = userRepository.clearDeviceTokens(userIds);
    log.info("🧹 무효 FCM 토큰 정리 완료: {}명", updated);
    return updated;
  }
}
