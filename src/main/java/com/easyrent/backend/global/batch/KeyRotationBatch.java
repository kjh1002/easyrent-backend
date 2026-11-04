package com.easyrent.backend.global.batch;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.domain.v1.user.entity.BankAccount;
import com.easyrent.backend.domain.v1.user.repository.BankAccountRepository;
import com.easyrent.backend.global.scheduling.ClusterJobLock;
import com.easyrent.backend.global.service.EncryptionService;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 암호화 키 로테이션(재암호화) 배치.
 *
 * <p><b>이 배치는 키를 생성하지 않는다.</b> 운영자가 시크릿으로 새 키({@code ENCRYPTION_KEY})와 구키({@code
 * ENCRYPTION_PREVIOUS_KEY}), 새 버전({@code ENCRYPTION_KEY_VERSION})을 주입하고 배포하면, 애플리케이션은 이중키로 구키 데이터도
 * 계속 복호화할 수 있는 상태가 된다. 이 배치는 그 상태에서 {@code key_version} 이 현재 버전과 다른 행을 찾아 복호화 → 현재 키로 재암호화 →
 * key_version 갱신을 점진적으로 수행한다.
 *
 * <p>대상: {@code bank_accounts.encrypted_account_number}, {@code contracts.landlord_account_number}
 * (deleted=false).
 *
 * <p>멱등: 이미 현재 버전인 행은 조회 대상에서 제외되므로 몇 번을 다시 돌려도 안전하다. 대상이 0건이면 아무 로그 없이 종료한다.
 *
 * <p>운영 절차는 docs/key-rotation.md 참고.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "encryption.key-rotation.enabled", havingValue = "true")
public class KeyRotationBatch {

  private static final int BATCH_SIZE = 100;

  private final BankAccountRepository bankAccountRepository;
  private final ContractRepository contractRepository;
  private final EncryptionService encryptionService;
  private final TransactionTemplate transactionTemplate;
  private final ClusterJobLock clusterJobLock;

  public KeyRotationBatch(
      BankAccountRepository bankAccountRepository,
      ContractRepository contractRepository,
      EncryptionService encryptionService,
      PlatformTransactionManager transactionManager,
      ClusterJobLock clusterJobLock) {
    this.bankAccountRepository = bankAccountRepository;
    this.contractRepository = contractRepository;
    this.encryptionService = encryptionService;
    this.transactionTemplate = new TransactionTemplate(transactionManager);
    this.clusterJobLock = clusterJobLock;
  }

  /** 로테이션 결과 요약. 수동 실행/모니터링용. */
  public record RotationResult(
      int keyVersion,
      int bankAccountsProcessed,
      int bankAccountsFailed,
      int contractsProcessed,
      int contractsFailed) {

    public int totalProcessed() {
      return bankAccountsProcessed + contractsProcessed;
    }

    public int totalFailed() {
      return bankAccountsFailed + contractsFailed;
    }
  }

  /** 매일 03:30 (기본값). 대상이 없으면 조용히 종료하므로 상시 활성화해도 안전하다. */
  @Scheduled(cron = "${encryption.key-rotation.cron:0 30 3 * * *}")
  public void scheduledRotate() {
    if (!clusterJobLock.acquire("key-rotation")) {
      return;
    }
    rotate();
  }

  /**
   * 재암호화 수행. 수동 실행용으로 public.
   *
   * @return 처리/실패 건수 요약
   */
  public RotationResult rotate() {
    int keyVersion = encryptionService.getCurrentKeyVersion();

    long pendingAccounts = bankAccountRepository.countByKeyVersionNot(keyVersion);
    long pendingContracts = contractRepository.countByKeyVersionNot(keyVersion);
    if (pendingAccounts == 0 && pendingContracts == 0) {
      // 마이그레이션 대상 없음 — 평시에는 로그를 남기지 않는다.
      return new RotationResult(keyVersion, 0, 0, 0, 0);
    }

    log.info(
        "키 로테이션 시작 - 대상 계좌 {}건, 계약 {}건, 목표 키 버전 {}, 이전 키 설정 여부 {}",
        pendingAccounts,
        pendingContracts,
        keyVersion,
        encryptionService.hasPreviousKey());

    Counts accounts =
        rotateAll(
            "bank_accounts",
            (lastId, pageable) ->
                bankAccountRepository.findForKeyRotation(keyVersion, lastId, pageable),
            BankAccount::getId,
            account -> {
              String stored = account.getEncryptedAccountNumber();
              if (stored != null && !stored.isBlank()) {
                String plain = encryptionService.decrypt(stored);
                account.setEncryptedAccountNumber(encryptionService.encrypt(plain));
              }
              account.setKeyVersion(keyVersion);
            });

    Counts contracts =
        rotateAll(
            "contracts",
            (lastId, pageable) ->
                contractRepository.findForKeyRotation(keyVersion, lastId, pageable),
            Contract::getId,
            contract -> {
              String stored = contract.getLandlordAccountNumber();
              if (stored != null && !stored.isBlank()) {
                String plain = encryptionService.decrypt(stored);
                contract.setLandlordAccountNumber(encryptionService.encrypt(plain));
              }
              contract.setKeyVersion(keyVersion);
            });

    RotationResult result =
        new RotationResult(
            keyVersion, accounts.processed, accounts.failed, contracts.processed, contracts.failed);

    if (result.totalFailed() > 0) {
      log.error(
          "키 로테이션 완료(실패 포함) - 성공 {}건, 실패 {}건 (계좌 {}/{}, 계약 {}/{}). 실패 건은 다음 실행에서 재시도됨.",
          result.totalProcessed(),
          result.totalFailed(),
          accounts.processed,
          accounts.failed,
          contracts.processed,
          contracts.failed);
    } else {
      log.info(
          "키 로테이션 완료 - 계좌 {}건, 계약 {}건 재암호화 (키 버전 {})",
          accounts.processed,
          contracts.processed,
          keyVersion);
    }
    return result;
  }

  /**
   * id 커서 기반으로 대상 전체를 100건씩 순회하며 재암호화.
   *
   * <p>커서는 실패 여부와 무관하게 전진하므로 복호화 불가 행이 있어도 무한 루프에 빠지지 않는다. 청크 단위 트랜잭션이라 한 청크의 성공분은 커밋되고, 건별 실패는 로그만
   * 남기고 계속 진행한다. 평문/키/암호문은 절대 로깅하지 않는다(id 와 건수만).
   */
  private <T> Counts rotateAll(
      String target,
      BiFunction<Long, Pageable, List<T>> finder,
      Function<T, Long> idGetter,
      Consumer<T> reEncrypt) {

    Pageable pageable = PageRequest.ofSize(BATCH_SIZE);
    Counts total = new Counts();
    long lastId = 0L;

    while (true) {
      final long cursor = lastId;
      Counts chunkCounts =
          transactionTemplate.execute(
              status -> {
                Counts counts = new Counts();
                List<T> chunk = finder.apply(cursor, pageable);
                for (T entity : chunk) {
                  counts.lastId = idGetter.apply(entity);
                  counts.fetched++;
                  try {
                    reEncrypt.accept(entity);
                    counts.processed++;
                  } catch (Exception e) {
                    // 복호화/암호화 실패 — 해당 행만 건너뛴다(엔티티 미변경이므로 롤백 대상 아님).
                    counts.failed++;
                    log.error(
                        "키 로테이션 실패 - target: {}, id: {}, cause: {}",
                        target,
                        counts.lastId,
                        e.getClass().getSimpleName());
                  }
                }
                return counts;
              });

      if (chunkCounts == null || chunkCounts.fetched == 0) {
        break;
      }
      total.processed += chunkCounts.processed;
      total.failed += chunkCounts.failed;
      lastId = chunkCounts.lastId;

      log.info("키 로테이션 진행 - target: {}, 누적 성공 {}건, 실패 {}건", target, total.processed, total.failed);
    }
    return total;
  }

  /** 청크/전체 집계용 가변 카운터. */
  private static final class Counts {
    private int fetched;
    private int processed;
    private int failed;
    private long lastId;
  }
}
