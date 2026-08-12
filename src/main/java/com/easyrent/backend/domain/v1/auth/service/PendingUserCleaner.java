package com.easyrent.backend.domain.v1.auth.service;

import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.domain.v1.user.repository.WithdrawalLogRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * 가입이 차단될 때 OAuth 콜백 단계에서 생성됐던 미완료(pending) 소셜 row 를 정리한다.
 *
 * <p>signup() 트랜잭션은 차단 예외로 롤백되므로, 같은 트랜잭션에서 삭제하면 삭제도 함께 취소된다. 따라서 삭제는 {@link
 * Propagation#REQUIRES_NEW} 로 독립 커밋해야 하며, 그러려면 self-invocation 프록시 우회를 피하기 위해 별도 빈으로 분리한다.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PendingUserCleaner {

  private final UserRepository userRepository;
  private final WithdrawalLogRepository withdrawalLogRepository;

  /** 가입 미완료 + 탈퇴 이력 없음 인 소셜 row 만 하드 삭제한다(안전장치). 가입 완료된 정상 회원이나 탈퇴 후 재활성화 대상 row 는 건드리지 않는다. */
  @Transactional(propagation = Propagation.REQUIRES_NEW)
  public void deleteIfOrphan(Long userId) {
    userRepository
        .findById(userId)
        .ifPresent(
            u -> {
              if (Boolean.TRUE.equals(u.getSignupCompleted())) return;
              if (withdrawalLogRepository.existsByUser_Id(userId)) return;
              userRepository.deleteById(userId);
              log.info("[Signup] 차단된 pending 소셜 row 정리 userId={}", userId);
            });
  }
}
