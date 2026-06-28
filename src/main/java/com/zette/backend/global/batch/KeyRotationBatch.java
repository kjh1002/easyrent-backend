package com.zette.backend.global.batch;

import com.zette.backend.domain.v1.user.entity.BankAccount;
import com.zette.backend.domain.v1.user.repository.BankAccountRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.encrypt.Encryptors;
import org.springframework.security.crypto.encrypt.TextEncryptor;
import org.springframework.security.crypto.keygen.KeyGenerators;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * 암호화 키 로테이션 배치.
 *
 * <p>90일 주기로 DB의 모든 계좌번호를 새 키로 재암호화. 실무: Vault/Secrets Manager 연동 권장.
 *
 * <p>실행 후 application.properties의 encryption.key를 새 키로 업데이트하고 애플리케이션 재시작 필요.
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "encryption.key-rotation.enabled", havingValue = "true")
public class KeyRotationBatch {

  private static final int BATCH_SIZE = 100;
  private static final int NEW_KEY_VERSION = 2; // 로테이션 시 증가

  @Value("${encryption.key:}")
  private String currentKey;

  @Value("${encryption.salt:}")
  private String salt;

  private final BankAccountRepository bankAccountRepository;
  private final TextEncryptor textEncryptor;

  /**
   * 90일마다 실행 (매월 1일 새벽 3시).
   *
   * <p>1. 기존 키로 전체 복호화 2. 새 키 생성 3. 새 키로 재암호화 4. 새 키를 환경변수에 설정 후 재시작 필요
   */
  @Scheduled(cron = "${encryption.key-rotation.cron:0 0 3 1 * ?}")
  @Transactional
  public void rotate() {
    if (currentKey == null || currentKey.isBlank() || salt == null || salt.isBlank()) {
      log.warn("키 로테이션 스킵: encryption.key 또는 encryption.salt 미설정");
      return;
    }

    List<BankAccount> accounts = bankAccountRepository.findByDeletedFalse();
    if (accounts.isEmpty()) {
      log.info("키 로테이션: 재암호화할 계좌 없음");
      return;
    }

    String newKey = KeyGenerators.string().generateKey() + KeyGenerators.string().generateKey();
    TextEncryptor newEncryptor = Encryptors.text(newKey, salt);

    int processed = 0;
    for (int i = 0; i < accounts.size(); i += BATCH_SIZE) {
      int end = Math.min(i + BATCH_SIZE, accounts.size());
      List<BankAccount> batch = accounts.subList(i, end);

      for (BankAccount acc : batch) {
        try {
          String plainText = textEncryptor.decrypt(acc.getEncryptedAccountNumber());
          acc.setEncryptedAccountNumber(newEncryptor.encrypt(plainText));
          acc.setKeyVersion(NEW_KEY_VERSION);
        } catch (Exception e) {
          log.error("키 로테이션 실패 - bankAccountId: {}", acc.getId(), e);
          throw new RuntimeException("키 로테이션 중 복호화 실패", e);
        }
        processed++;
      }
      bankAccountRepository.saveAll(batch);
      log.info("키 로테이션 진행: {}/{}", processed, accounts.size());
    }

    log.info(
        "키 로테이션 완료. 처리 건수: {}. 새 키를 application.properties의 encryption.key에 설정 후 애플리케이션 재시작 필요.",
        processed);
    log.debug("새 encryption.key 생성됨 (운영 환경에서는 로그 노출 금지)");
  }
}
