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
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.ResponseEntity;

@Tag(name = "사용자", description = "사용자 API")
public interface UserControllerApi {

  @Operation(summary = "내 정보 조회", description = "로그인한 사용자 정보 조회")
  @ApiResponse(responseCode = "200", description = "성공")
  ResponseEntity<UserMeResponse> getMe();

  @Operation(summary = "내 정보 수정", description = "이름/이메일 수정")
  @ApiResponse(responseCode = "200", description = "성공")
  ResponseEntity<UserMeResponse> updateMe(@Valid UserUpdateRequest request);

  @Operation(summary = "알림 설정 조회", description = "알림 설정 조회")
  @ApiResponse(responseCode = "200", description = "성공")
  ResponseEntity<NotificationSettingsResponse> getNotificationSettings();

  @Operation(summary = "알림 설정 변경", description = "알림 설정 변경")
  @ApiResponse(responseCode = "200", description = "성공")
  ResponseEntity<NotificationSettingsUpdateResponse> updateNotificationSettings(
      @Valid NotificationSettingsRequest request);

  @Operation(summary = "디바이스 토큰 등록", description = "FCM 디바이스 토큰 저장")
  @ApiResponse(responseCode = "200", description = "성공")
  ResponseEntity<MessageResponse> registerDeviceToken(@Valid DeviceTokenRequest request);

  @Operation(summary = "탈퇴 가능 여부", description = "탈퇴 전 검증")
  @ApiResponse(responseCode = "200", description = "성공")
  ResponseEntity<WithdrawalValidateResponse> validateWithdrawal();

  @Operation(summary = "회원 탈퇴", description = "회원 탈퇴 (소프트 삭제)")
  @ApiResponse(responseCode = "200", description = "성공")
  @ApiResponse(responseCode = "400", description = "탈퇴 불가")
  ResponseEntity<WithdrawalResponse> withdraw(@Valid WithdrawalRequest request);

  @Operation(summary = "계정 복구", description = "탈퇴 계정 복구 (30일 이내)")
  @ApiResponse(responseCode = "200", description = "성공")
  @ApiResponse(responseCode = "410", description = "복구 기간 만료")
  ResponseEntity<RestoreResponse> restore(@Valid RestoreRequest request);

  @Operation(summary = "추천인 코드 조회", description = "내 추천 코드 및 추천 링크 조회")
  @ApiResponse(responseCode = "200", description = "성공")
  ResponseEntity<ReferralResponse> getReferral();

  @Operation(summary = "추천인 코드 유효성 검사", description = "회원가입 시 입력한 추천인 코드가 실제 존재하는지 확인")
  @ApiResponse(responseCode = "200", description = "성공")
  ResponseEntity<ReferralCodeCheckResponse> checkReferralCode(String code);

  @Operation(summary = "계좌 등록", description = "환불/정기이체용 계좌를 AES-256으로 암호화하여 저장")
  @ApiResponse(responseCode = "200", description = "성공")
  ResponseEntity<MessageResponse> registerBankAccount(@Valid BankAccountRegisterRequest request);

  @Operation(summary = "계좌 목록 조회", description = "마스킹된 계좌 목록을 조회")
  @ApiResponse(responseCode = "200", description = "성공")
  ResponseEntity<List<BankAccountResponse>> getBankAccounts();

  @Operation(summary = "계좌 수정", description = "계좌 정보 수정 (은행, 계좌번호, 예금주명, 기본 계좌 여부)")
  @ApiResponse(responseCode = "200", description = "성공")
  ResponseEntity<MessageResponse> updateBankAccount(
      Long accountId, @Valid BankAccountUpdateRequest request);

  @Operation(summary = "계좌 삭제", description = "사용자 계좌 삭제 (soft delete)")
  @ApiResponse(responseCode = "200", description = "성공")
  ResponseEntity<MessageResponse> deleteBankAccount(Long accountId);

  record MessageResponse(String message) {}
}
