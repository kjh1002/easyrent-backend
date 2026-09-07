package com.easyrent.backend.domain.v1.user.service;

import com.easyrent.backend.domain.v1.user.entity.WithdrawalLog;
import com.easyrent.backend.domain.v1.user.repository.WithdrawalLogRepository;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 개인정보 파기(PIPA) 실행 서비스.
 *
 * <ul>
 *   <li>{@link #backfillPhoneHmacChunk(int)} — 원본 phone 이 남아있는 과거 탈퇴 로그에 phone_hmac 을 채운다.
 *   <li>{@link #anonymizeExpired(LocalDateTime)} — 복구창이 지난 탈퇴 로그의 원본 PII 를 null 로 파기한다.
 * </ul>
 *
 * <p>두 작업은 청크/트랜잭션 경계를 분리하기 위해 별도 메서드로 두고, 실행 순서는 스케줄러가 결정한다. 건수만 로깅하고 원본 PII 는 절대 로깅하지 않는다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PrivacyPurgeService {

  private final WithdrawalLogRepository withdrawalLogRepository;
  private final PhoneHmacService phoneHmacService;

  /**
   * phone_hmac 이 비어있는 행을 chunkSize 만큼 채운다. 처리한 행 수를 반환하며, 0 이면 남은 대상이 없다는 뜻이다. 트랜잭션을 청크 단위로 끊어 중간에
   * 실패해도 이미 채운 분은 커밋된 상태로 남는다.
   */
  @Transactional
  public int backfillPhoneHmacChunk(int chunkSize) {
    List<WithdrawalLog> targets =
        withdrawalLogRepository.findByPhoneIsNotNullAndPhoneHmacIsNull(
            PageRequest.of(0, chunkSize));
    for (WithdrawalLog wl : targets) {
      wl.backfillPhoneHmac(phoneHmacService.hmac(wl.getPhone()));
    }
    return targets.size();
  }

  /** cutoff 이전 탈퇴 로그의 phone/email/name 을 null 로 파기한다. phone_hmac 과 user_id 는 건드리지 않는다. */
  @Transactional
  public int anonymizeExpired(LocalDateTime cutoff) {
    return withdrawalLogRepository.anonymizeExpired(cutoff);
  }
}
