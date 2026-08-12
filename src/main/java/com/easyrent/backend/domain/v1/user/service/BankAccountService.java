package com.easyrent.backend.domain.v1.user.service;

import com.easyrent.backend.domain.v1.user.dto.BankAccountResponse;
import com.easyrent.backend.domain.v1.user.dto.BankAccountUpdateRequest;
import com.easyrent.backend.domain.v1.user.entity.BankAccount;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.BankAccountRepository;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.service.EncryptionService;
import com.easyrent.backend.global.util.MaskingUtil;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 사용자 계좌 등록/조회/삭제. 계좌번호 암호화 저장. */
@Service
@RequiredArgsConstructor
public class BankAccountService {

  private final BankAccountRepository bankAccountRepository;
  private final UserRepository userRepository;
  private final EncryptionService encryptionService;

  @Transactional
  public BankAccount register(
      Long userId,
      String bankCode,
      String bankName,
      String accountNumber,
      String accountHolder,
      Boolean isDefault) {
    User user =
        userRepository
            .findByIdAndDeletedFalse(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    String encrypted = encryptionService.encrypt(accountNumber);
    int keyVersion = encryptionService.getCurrentKeyVersion();

    if (Boolean.TRUE.equals(isDefault)) {
      bankAccountRepository
          .findByUserIdAndDeletedFalseOrderByIsDefaultDescCreatedAtAsc(userId)
          .forEach(acc -> acc.setIsDefault(false));
    }

    BankAccount account =
        BankAccount.builder()
            .user(user)
            .bankCode(bankCode)
            .bankName(bankName)
            .encryptedAccountNumber(encrypted)
            .accountHolder(accountHolder)
            .keyVersion(keyVersion)
            .isDefault(isDefault != null ? isDefault : false)
            .build();

    return bankAccountRepository.save(account);
  }

  public List<BankAccountResponse> getAccounts(Long userId) {
    List<BankAccount> accounts =
        bankAccountRepository.findByUserIdAndDeletedFalseOrderByIsDefaultDescCreatedAtAsc(userId);

    return accounts.stream()
        .map(
            acc -> {
              String decrypted = encryptionService.decrypt(acc.getEncryptedAccountNumber());
              String masked = MaskingUtil.maskAccountNumber(decrypted);
              return BankAccountResponse.builder()
                  .id(acc.getId())
                  .bankCode(acc.getBankCode())
                  .bankName(acc.getBankName())
                  .accountNumber(decrypted)
                  .accountNumberMasked(masked)
                  .accountHolder(acc.getAccountHolder())
                  .isDefault(acc.getIsDefault())
                  .build();
            })
        .toList();
  }

  /**
   * 계좌 정보 수정.
   *
   * <p>null 로 전달된 필드는 수정하지 않습니다. isDefault=true 인 경우 다른 계좌의 기본 플래그는 해제됩니다.
   */
  @Transactional
  public void update(Long userId, Long accountId, BankAccountUpdateRequest request) {
    BankAccount account =
        bankAccountRepository
            .findByIdAndUserIdAndDeletedFalse(accountId, userId)
            .orElseThrow(() -> new CustomException(ErrorCode.RESOURCE_NOT_FOUND));

    // 은행 코드/이름 수정
    if (request.getBankCode() != null) {
      account.setBankCode(request.getBankCode());
    }
    if (request.getBankName() != null) {
      account.setBankName(request.getBankName());
    }

    // 계좌번호 수정 시 재암호화
    if (request.getAccountNumber() != null && !request.getAccountNumber().isBlank()) {
      String encrypted = encryptionService.encrypt(request.getAccountNumber());
      account.setEncryptedAccountNumber(encrypted);
      account.setKeyVersion(encryptionService.getCurrentKeyVersion());
    }

    // 예금주명 수정
    if (request.getAccountHolder() != null) {
      account.setAccountHolder(request.getAccountHolder());
    }

    // 기본 계좌 여부 처리
    if (request.getIsDefault() != null) {
      boolean makeDefault = Boolean.TRUE.equals(request.getIsDefault());
      if (makeDefault) {
        bankAccountRepository
            .findByUserIdAndDeletedFalseOrderByIsDefaultDescCreatedAtAsc(userId)
            .forEach(acc -> acc.setIsDefault(false));
      }
      account.setIsDefault(makeDefault);
    }

    bankAccountRepository.save(account);
  }

  @Transactional
  public void delete(Long userId, Long accountId) {
    BankAccount account =
        bankAccountRepository
            .findByIdAndUserIdAndDeletedFalse(accountId, userId)
            .orElseThrow(() -> new CustomException(ErrorCode.RESOURCE_NOT_FOUND));
    account.setDeleted(true);
    bankAccountRepository.save(account);
  }
}
