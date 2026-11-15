package com.easyrent.backend.domain.v1.user.service;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.payment.repository.PaymentRepository;
import com.easyrent.backend.domain.v1.user.entity.BenefitGrant;
import com.easyrent.backend.domain.v1.user.entity.BenefitGrant.BenefitType;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.entity.WithdrawalLog;
import com.easyrent.backend.domain.v1.user.repository.BenefitGrantRepository;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.domain.v1.user.repository.WithdrawalLogRepository;
import com.easyrent.backend.global.util.OciUtil;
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
  private final UserRepository userRepository;
  private final BenefitGrantRepository benefitGrantRepository;
  private final ContractRepository contractRepository;
  private final PaymentRepository paymentRepository;
  private final OciUtil ociUtil;

  /**
   * 법정 보존 기간이 끝난 분리 보관 거래 정보 파기 — 탈퇴 후 복구 기간을 넘긴 회원의 계약 중 cutoff(5년 전) 이후 변동이 없는 것의 계약서·이체확인증 파일을
   * 지우고 계약·결제의 식별 정보를 지운다. 파일 삭제에 실패한 계약은 건드리지 않고 다음 실행에서 다시 시도한다.
   *
   * @return 파기한 계약 수
   */
  // ponytail: 계약·결제 본체만 파기. transfer_requests·알림 이력 등 부속 테이블과 버킷 버전 이력은 범위 밖 — 첫 만료(2031년) 전에 확장.
  @Transactional
  public int destroyRetentionExpired(
      LocalDateTime cutoff, LocalDateTime recoveryCutoff, int chunkSize) {
    LocalDateTime now = LocalDateTime.now();
    int destroyed = 0;
    for (Contract c :
        contractRepository.findRetentionExpired(
            cutoff, recoveryCutoff, PageRequest.of(0, chunkSize))) {
      List<Payment> payments = paymentRepository.findByContractId(c.getId());
      boolean filesGone =
          ociUtil.deleteObject(c.getContractFileUrl())
              & ociUtil.deleteObject(c.getExtensionFileUrl())
              & ociUtil.deleteObject(c.getBusinessFileUrl());
      for (Payment p : payments) {
        filesGone &= ociUtil.deleteObject(p.getTransferReceiptUrl());
      }
      if (!filesGone) {
        log.warn("[PrivacyPurge] 파일 삭제 실패 — 계약 파기 보류 contractId={}", c.getId());
        continue;
      }
      payments.forEach(Payment::destroyPii);
      c.destroyPii(now);
      destroyed++;
    }
    return destroyed;
  }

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

  /**
   * 보관기간(1년) 지난 재가입 방지 정보 파기: 탈퇴 로그의 phone_hmac, 혜택 지급 이력. 개인정보 처리방침의 "탈퇴일(지급일)로부터 1년" 고지와 일치해야 한다.
   */
  @Transactional
  public int purgeRetentionExpired(LocalDateTime cutoff) {
    return withdrawalLogRepository.purgePhoneHmacBefore(cutoff)
        + benefitGrantRepository.deleteGrantedBefore(cutoff);
  }

  /**
   * phone_hmac 이 비어 있는 미탈퇴 회원에 값을 채운다(컬럼 추가 전 가입자). id 커서로 청크 처리하며, 이미 같은 HMAC 을 가진 활성 회원이 있으면(과거
   * 중복 데이터) 건너뛰고 경고만 남긴다. 다음 커서(마지막 id)를 반환, 대상이 없으면 -1.
   */
  @Transactional
  public long backfillUserPhoneHmacChunk(long afterId, int chunkSize) {
    List<User> targets =
        userRepository
            .findByIdGreaterThanAndDeletedFalseAndPhoneIsNotNullAndPhoneHmacIsNullOrderByIdAsc(
                afterId, PageRequest.of(0, chunkSize));
    for (User user : targets) {
      String hmac = phoneHmacService.hmac(user.getPhone());
      recordPastBenefits(user, hmac);
      if (userRepository.existsByPhoneHmac(hmac)) {
        log.warn("[PrivacyPurge] 활성 회원 휴대폰 중복 — phone_hmac 미설정 userId={}", user.getId());
        userRepository.saveAndFlush(user);
        continue;
      }
      user.setPhoneHmac(hmac);
      userRepository.saveAndFlush(user);
    }
    return targets.isEmpty() ? -1 : targets.get(targets.size() - 1).getId();
  }

  /**
   * phone_hmac 도입 이전 가입자의 혜택 수령 이력을 지급 이력(benefit_grants)에 옮긴다. 옮기지 않으면 번호를 바꾼 뒤 옛 번호로 다시 받을 수 있다.
   *
   * <p>전제: phone_hmac 과 "추천 보상은 친구 첫 송금 시 지급"은 같은 배포에 들어간다. 그 이전 배포는 가입 즉시 추천인에게 보상을 지급했으므로,
   * backfill 대상(phone_hmac 없음 = 이번 배포 전 가입자)의 추천 관계는 이미 지급된 것으로 본다. 지급 시각은 실제 가입일(createdAt).
   */
  private void recordPastBenefits(User user, String hmac) {
    if (Boolean.TRUE.equals(user.getSignupCompleted())
        && !benefitGrantRepository.existsByPhoneHmacAndBenefitType(hmac, BenefitType.SIGNUP)) {
      benefitGrantRepository.save(
          new BenefitGrant(hmac, BenefitType.SIGNUP, user.getId(), user.getCreatedAt()));
    }
    if (user.getReferredBy() != null && user.getReferralRewardedAt() == null) {
      user.setReferralRewardedAt(user.getCreatedAt()); // 이전 정책에서 가입 시 이미 지급 — 첫 송금 시 재지급 방지
      if (!benefitGrantRepository.existsByPhoneHmacAndBenefitType(hmac, BenefitType.REFERRAL)) {
        benefitGrantRepository.save(
            new BenefitGrant(hmac, BenefitType.REFERRAL, user.getId(), user.getCreatedAt()));
      }
    }
  }

  /** cutoff 이전 탈퇴 로그의 phone/email/name 을 null 로 파기한다. phone_hmac 과 user_id 는 건드리지 않는다. */
  @Transactional
  public int anonymizeExpired(LocalDateTime cutoff) {
    return withdrawalLogRepository.anonymizeExpired(cutoff);
  }
}
