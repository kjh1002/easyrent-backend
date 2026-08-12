package com.easyrent.backend.domain.v1.user.controller;

import com.easyrent.backend.domain.v1.user.dto.BankAccountRegisterRequest;
import com.easyrent.backend.domain.v1.user.dto.BankAccountResponse;
import com.easyrent.backend.domain.v1.user.dto.BankAccountUpdateRequest;
import com.easyrent.backend.domain.v1.user.dto.DeviceTokenRequest;
import com.easyrent.backend.domain.v1.user.dto.NotificationSettingsRequest;
import com.easyrent.backend.domain.v1.user.dto.NotificationSettingsResponse;
import com.easyrent.backend.domain.v1.user.dto.NotificationSettingsUpdateResponse;
import com.easyrent.backend.domain.v1.user.dto.ReferralCodeCheckResponse;
import com.easyrent.backend.domain.v1.user.dto.ReferralResponse;
import com.easyrent.backend.domain.v1.user.dto.RestoreRequest;
import com.easyrent.backend.domain.v1.user.dto.RestoreResponse;
import com.easyrent.backend.domain.v1.user.dto.UserMeResponse;
import com.easyrent.backend.domain.v1.user.dto.UserUpdateRequest;
import com.easyrent.backend.domain.v1.user.dto.WithdrawalRequest;
import com.easyrent.backend.domain.v1.user.dto.WithdrawalResponse;
import com.easyrent.backend.domain.v1.user.dto.WithdrawalValidateResponse;
import com.easyrent.backend.domain.v1.user.service.BankAccountService;
import com.easyrent.backend.domain.v1.user.service.UserService;
import com.easyrent.backend.domain.v1.user.service.WithdrawalService;
import com.easyrent.backend.global.security.UserPrincipal;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 사용자 API - 프로필, 알림 설정, 탈퇴/복구, 추천인 */
@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController implements UserControllerApi {

  private final UserService userService;
  private final WithdrawalService withdrawalService;
  private final BankAccountService bankAccountService;

  private Long getCurrentUserId() {
    return ((UserPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal())
        .getId();
  }

  @Override
  @GetMapping("/me")
  public ResponseEntity<UserMeResponse> getMe() {
    UserMeResponse response = userService.getMe(getCurrentUserId());
    return ResponseEntity.ok(response);
  }

  @Override
  @PatchMapping("/me")
  public ResponseEntity<UserMeResponse> updateMe(@RequestBody @Valid UserUpdateRequest request) {
    UserMeResponse response = userService.updateMe(getCurrentUserId(), request);
    return ResponseEntity.ok(response);
  }

  @Override
  @GetMapping("/me/notification-settings")
  public ResponseEntity<NotificationSettingsResponse> getNotificationSettings() {
    NotificationSettingsResponse response = userService.getNotificationSettings(getCurrentUserId());
    return ResponseEntity.ok(response);
  }

  @Override
  @PatchMapping("/me/notification-settings")
  public ResponseEntity<NotificationSettingsUpdateResponse> updateNotificationSettings(
      @RequestBody @Valid NotificationSettingsRequest request) {
    NotificationSettingsUpdateResponse response =
        userService.updateNotificationSettings(getCurrentUserId(), request);
    return ResponseEntity.ok(response);
  }

  @Override
  @PostMapping("/me/device-token")
  public ResponseEntity<MessageResponse> registerDeviceToken(
      @RequestBody @Valid DeviceTokenRequest request) {
    userService.registerDeviceToken(getCurrentUserId(), request);
    return ResponseEntity.ok(new MessageResponse("디바이스 토큰이 등록되었습니다."));
  }

  @Override
  @GetMapping("/withdrawal/validate")
  public ResponseEntity<WithdrawalValidateResponse> validateWithdrawal() {
    WithdrawalValidateResponse response = withdrawalService.validateWithdrawal(getCurrentUserId());
    return ResponseEntity.ok(response);
  }

  @Override
  @PostMapping("/withdrawal")
  public ResponseEntity<WithdrawalResponse> withdraw(
      @RequestBody @Valid WithdrawalRequest request) {
    WithdrawalResponse response = withdrawalService.withdraw(getCurrentUserId(), request);
    return ResponseEntity.ok(response);
  }

  @Override
  @PostMapping("/restore")
  public ResponseEntity<RestoreResponse> restore(@RequestBody @Valid RestoreRequest request) {
    RestoreResponse response = withdrawalService.restore(request);
    return ResponseEntity.ok(response);
  }

  @Override
  @GetMapping("/me/referral")
  public ResponseEntity<ReferralResponse> getReferral() {
    ReferralResponse response = userService.getReferral(getCurrentUserId());
    return ResponseEntity.ok(response);
  }

  @Override
  @GetMapping("/referral/{code}/exists")
  public ResponseEntity<ReferralCodeCheckResponse> checkReferralCode(@PathVariable String code) {
    Long userId = null;
    try {
      userId = getCurrentUserId();
    } catch (Exception ignored) {
      // 비인증 호출도 허용 — 그 경우 applicableForCurrentUser 판단 생략 (valid 만 채움)
    }
    return ResponseEntity.ok(userService.checkReferralCode(code, userId));
  }

  @Override
  @PostMapping("/me/bank-accounts")
  public ResponseEntity<MessageResponse> registerBankAccount(
      @RequestBody @Valid BankAccountRegisterRequest request) {
    bankAccountService.register(
        getCurrentUserId(),
        request.getBankCode(),
        request.getBankName(),
        request.getAccountNumber(),
        request.getAccountHolder(),
        request.getIsDefault());
    return ResponseEntity.ok(new MessageResponse("계좌가 등록되었습니다."));
  }

  @Override
  @GetMapping("/me/bank-accounts")
  public ResponseEntity<List<BankAccountResponse>> getBankAccounts() {
    List<BankAccountResponse> accounts = bankAccountService.getAccounts(getCurrentUserId());
    return ResponseEntity.ok(accounts);
  }

  @Override
  @PatchMapping("/me/bank-accounts/{id}")
  public ResponseEntity<MessageResponse> updateBankAccount(
      @PathVariable("id") Long accountId, @RequestBody @Valid BankAccountUpdateRequest request) {
    bankAccountService.update(getCurrentUserId(), accountId, request);
    return ResponseEntity.ok(new MessageResponse("계좌가 수정되었습니다."));
  }

  @Override
  @DeleteMapping("/me/bank-accounts/{id}")
  public ResponseEntity<MessageResponse> deleteBankAccount(@PathVariable("id") Long accountId) {
    bankAccountService.delete(getCurrentUserId(), accountId);
    return ResponseEntity.ok(new MessageResponse("계좌가 삭제되었습니다."));
  }
}
