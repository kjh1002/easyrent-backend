package com.zette.backend.domain.v1.auth.controller;

import com.zette.backend.domain.v1.auth.dto.request.FindAccountRequest;
import com.zette.backend.domain.v1.auth.dto.request.LoginRequest;
import com.zette.backend.domain.v1.auth.dto.request.RefreshRequest;
import com.zette.backend.domain.v1.auth.dto.request.SignupRequest;
import com.zette.backend.domain.v1.auth.dto.request.SmsSendRequest;
import com.zette.backend.domain.v1.auth.dto.request.SmsVerifyRequest;
import com.zette.backend.domain.v1.auth.dto.response.AuthResponse;
import com.zette.backend.domain.v1.auth.dto.response.FindAccountResponse;
import com.zette.backend.domain.v1.auth.dto.response.LogoutResponse;
import com.zette.backend.domain.v1.auth.dto.response.RefreshResponse;
import com.zette.backend.domain.v1.auth.dto.response.SmsSendResponse;
import com.zette.backend.domain.v1.auth.dto.response.SmsVerifyResponse;
import com.zette.backend.global.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;

/** 인증 API 스펙 (Swagger 문서용) */
@Tag(name = "인증", description = "인증 API")
public interface AuthControllerApi {

  @Operation(summary = "SMS 인증번호 발송", description = "전화번호로 6자리 인증번호 발송")
  @ApiResponse(responseCode = "200", description = "성공")
  @ApiResponse(responseCode = "429", description = "너무 많은 요청")
  ResponseEntity<SmsSendResponse> sendSms(@Valid SmsSendRequest request);

  @Operation(summary = "SMS 인증 확인", description = "인증번호 검증")
  @ApiResponse(responseCode = "200", description = "성공")
  @ApiResponse(responseCode = "400", description = "인증번호 불일치")
  @ApiResponse(responseCode = "410", description = "인증번호 만료")
  ResponseEntity<SmsVerifyResponse> verifySms(@Valid SmsVerifyRequest request);

  @Operation(summary = "회원가입", description = "소셜 로그인 후 회원가입 완료 (JWT 필수)")
  @ApiResponse(responseCode = "201", description = "회원가입 성공")
  @ApiResponse(responseCode = "409", description = "이미 가입된 전화번호")
  @ApiResponse(responseCode = "400", description = "전화번호 인증 필요")
  ResponseEntity<AuthResponse> signup(
      @AuthenticationPrincipal UserPrincipal userPrincipal, @Valid SignupRequest request);

  @Operation(summary = "로그인", description = "소셜 로그인")
  @ApiResponse(responseCode = "200", description = "성공")
  @ApiResponse(responseCode = "404", description = "가입되지 않은 사용자")
  @ApiResponse(responseCode = "403", description = "탈퇴한 계정")
  ResponseEntity<AuthResponse> login(@Valid LoginRequest request);

  @Operation(summary = "토큰 갱신", description = "Refresh Token으로 Access Token 재발급")
  @ApiResponse(responseCode = "200", description = "성공")
  @ApiResponse(responseCode = "401", description = "유효하지 않은 리프레시 토큰")
  ResponseEntity<RefreshResponse> refresh(@Valid RefreshRequest request);

  @Operation(summary = "로그아웃", description = "Refresh Token 무효화")
  @ApiResponse(responseCode = "200", description = "성공")
  ResponseEntity<LogoutResponse> logout();

  @Operation(summary = "아이디 찾기", description = "전화번호로 계정 찾기 (SMS 인증 필수)")
  @ApiResponse(responseCode = "200", description = "성공")
  @ApiResponse(responseCode = "404", description = "가입된 계정 없음")
  ResponseEntity<FindAccountResponse> findAccount(@Valid FindAccountRequest request);

  @Operation(
      summary = "토큰 검증",
      description = "Access Token 유효 여부 확인. 200이면 valid: true, 만료/무효면 401")
  @ApiResponse(responseCode = "200", description = "유효한 토큰")
  @ApiResponse(responseCode = "401", description = "만료 또는 무효")
  ResponseEntity<Map<String, Boolean>> verify();
}
