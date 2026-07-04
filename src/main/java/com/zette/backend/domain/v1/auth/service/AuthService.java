package com.zette.backend.domain.v1.auth.service;

import com.zette.backend.domain.v1.auth.dto.request.FindAccountRequest;
import com.zette.backend.domain.v1.auth.dto.request.LoginRequest;
import com.zette.backend.domain.v1.auth.dto.request.SignupRequest;
import com.zette.backend.domain.v1.auth.dto.response.AuthResponse;
import com.zette.backend.domain.v1.auth.dto.response.AuthUserResponse;
import com.zette.backend.domain.v1.auth.dto.response.FindAccountResponse;
import com.zette.backend.domain.v1.auth.dto.response.RefreshResponse;
import com.zette.backend.domain.v1.coupon.entity.Coupon;
import com.zette.backend.domain.v1.coupon.entity.Coupon.DiscountType;
import com.zette.backend.domain.v1.coupon.entity.UserCoupon;
import com.zette.backend.domain.v1.coupon.repository.CouponRepository;
import com.zette.backend.domain.v1.coupon.repository.UserCouponRepository;
import com.zette.backend.domain.v1.point.entity.Point.PointType;
import com.zette.backend.domain.v1.point.service.PointService;
import com.zette.backend.domain.v1.terms.entity.TermsAgreement;
import com.zette.backend.domain.v1.terms.entity.TermsUser;
import com.zette.backend.domain.v1.terms.repository.TermsAgreementRepository;
import com.zette.backend.domain.v1.terms.repository.TermsUserRepository;
import com.zette.backend.domain.v1.user.entity.User;
import com.zette.backend.domain.v1.user.repository.UserRepository;
import com.zette.backend.domain.v1.user.repository.WithdrawalLogRepository;
import com.zette.backend.global.exception.CustomException;
import com.zette.backend.global.exception.ErrorCode;
import com.zette.backend.global.security.JwtTokenProvider;
import com.zette.backend.global.util.MaskingUtil;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 인증 비즈니스 로직 - 회원가입(SMS 인증 필수), 로그인, 토큰 갱신, 로그아웃, 아이디 찾기, 추천인 포인트 지급 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

  private static final int REFERRER_POINTS = 5000; // 추천인 지급 포인트
  private static final int NEW_USER_POINTS = 1000; // 신규 가입 지급 포인트
  private static final String INVITEE_COUPON_CODE = "INVITE_FEE_10"; // 초대받은 친구 지급 쿠폰

  private final UserRepository userRepository;
  private final WithdrawalLogRepository withdrawalLogRepository;
  private final JwtTokenProvider jwtTokenProvider;
  private final SmsService smsService;
  private final TermsAgreementRepository termsAgreementRepository;
  private final TermsUserRepository termsUserRepository;
  private final PointService pointService;
  private final CouponRepository couponRepository;
  private final UserCouponRepository userCouponRepository;
  private final PendingUserCleaner pendingUserCleaner;

  /**
   * 회원가입 전화번호 인증 발송 전 사전 중복 검사용. 활성(미삭제) 회원이 이미 이 번호를 보유하면 true. (탈퇴/재가입 등 세부 분기는 signup 단계에서 최종
   * 판정하므로 여기선 활성 회원만 본다.)
   */
  @Transactional(readOnly = true)
  public boolean isPhoneTakenByActiveUser(String phone) {
    return userRepository.findByPhoneAndDeletedFalse(phone).isPresent();
  }

  /** 소셜 로그인된 유저의 회원가입 완료 (JWT로 유저 식별, 프로필·이메일·약관 동의 저장) */
  @Transactional
  public AuthResponse signup(Long userId, SignupRequest request) {
    User user =
        userRepository
            .findByIdAndDeletedFalse(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    // 멱등성: 이미 가입 완료된 user 가 같은 JWT 로 다시 signup 호출하는 경우 차단.
    // (가입 완료 후 뒤로가기 → SMS 재인증 → signup 재호출 시 신규가입 보너스 중복 적립 어뷰징 차단)
    if (Boolean.TRUE.equals(user.getSignupCompleted())) {
      throw new CustomException(ErrorCode.SIGNUP_ALREADY_COMPLETED);
    }

    smsService.validateVerifyToken(request.getVerifyToken());
    String phone = smsService.getPhoneFromVerifyToken(request.getVerifyToken());

    // ---- 재가입/중복가입 검출 ----
    // Tier 1a: 활성 사용자 중 동일 휴대폰 존재
    //   같은 소셜이면 PHONE_ALREADY_EXISTS, 다른 소셜이면 ALREADY_REGISTERED_OTHER_SOCIAL.
    userRepository
        .findByPhoneAndDeletedFalse(phone)
        .filter(u -> !u.getId().equals(userId))
        .ifPresent(
            u -> {
              boolean differentSocial =
                  u.getProvider() != null
                      && user.getProvider() != null
                      && !u.getProvider().equalsIgnoreCase(user.getProvider());
              // 차단 확정 — OAuth 콜백 때 생성됐던 미완료 소셜 row 를 정리(별도 트랜잭션 커밋)한 뒤 예외.
              pendingUserCleaner.deleteIfOrphan(userId);
              throw new CustomException(
                  differentSocial
                      ? ErrorCode.ALREADY_REGISTERED_OTHER_SOCIAL
                      : ErrorCode.PHONE_ALREADY_EXISTS);
            });

    // Tier 1b: Cross-social 탈퇴 이력 — 다른 user_id 의 WithdrawalLog 에 같은 폰 → 차단.
    //   (네이버로 가입·탈퇴 후 카카오로 우회 재가입 시도)
    if (withdrawalLogRepository.existsByPhoneAndUser_IdNot(phone, userId)) {
      pendingUserCleaner.deleteIfOrphan(userId);
      throw new CustomException(ErrorCode.ALREADY_REGISTERED_OTHER_SOCIAL);
    }

    // Tier 2: 같은 user_id 로 WithdrawalLog 존재 → 같은 소셜계정 재가입 확정 (허용 + 보너스 차단)
    //   탈퇴 시 row 가 재활성화되므로 userId 가 같음. WithdrawalLog 는 user_id FK 로 매달려 있음.
    boolean isReturningUser = withdrawalLogRepository.existsByUser_Id(userId);

    Long referredBy = null;
    String referralWarning = null;
    if (request.getReferralCode() != null && !request.getReferralCode().isBlank()) {
      if (isReturningUser) {
        // 재가입자: 추천인 보너스 차단 + 경고. 가입은 계속.
        referralWarning = "이미 가입된 내역이 있어 추천인 등록에 실패했어요.";
      } else {
        referredBy =
            userRepository
                .findByReferralCodeAndDeletedFalse(request.getReferralCode())
                .map(User::getId)
                .filter(id -> !id.equals(userId))
                .orElse(null);
        // 코드 입력했는데 매칭 실패 (없거나, 탈퇴자 코드라 deletedFalse 필터에서 제외됨)
        if (referredBy == null) {
          referralWarning = "유효하지 않은 추천인 코드예요.";
        }
      }
    }
    // 코드 미입력 + 재가입자 케이스는 별도 안내 없음 (혜택 제외는 묵시적으로 처리).

    user.setName(request.getName());
    user.setPhone(phone);
    user.setBirthDate(parseBirth(request.getBirth()));
    user.setReferredBy(referredBy);
    if (request.getEmail() != null && !request.getEmail().isBlank()) {
      user.setEmail(request.getEmail());
    }
    userRepository.save(user);

    LocalDateTime agreedAt = LocalDateTime.now();
    for (var item : request.getTermsAgreements()) {
      TermsAgreement terms =
          termsAgreementRepository
              .findByCodeAndIsActiveTrue(item.getCode())
              .orElseThrow(() -> new CustomException(ErrorCode.TERMS_NOT_FOUND));
      termsUserRepository.save(
          TermsUser.builder()
              .user(user)
              .termsAgreement(terms)
              .agreedAt(agreedAt)
              .agree(item.getAgreed())
              .build());
    }

    if (referredBy != null) {
      pointService.addPoints(referredBy, REFERRER_POINTS, PointType.EARN, "친구 초대 보상");
    }

    user.setSignupCompleted(true);
    userRepository.save(user);

    // 재가입자 어뷰징 방어: 신규 가입 보너스(포인트/쿠폰)와 추천 보너스 모두 미지급.
    if (!isReturningUser) {
      pointService.addPoints(user.getId(), NEW_USER_POINTS, PointType.EARN, "신규 가입 축하 포인트");
    }

    // 신규 가입자에게 활성 FEE_DISCOUNT 쿠폰 전체 발급 (idempotent). INVITE_ prefix는 초대 전용이므로 제외.
    for (Coupon coupon : couponRepository.findAll()) {
      if (isReturningUser) break; // 재가입자는 신규 가입 쿠폰 미지급
      if (!Boolean.TRUE.equals(coupon.getIsActive())) continue;
      if (coupon.getDiscountType() != DiscountType.FEE_DISCOUNT) continue;
      if (coupon.getCouponCode() != null && coupon.getCouponCode().startsWith("INVITE_")) continue;
      if (userCouponRepository.existsByUserIdAndCouponId(user.getId(), coupon.getId())) continue;
      userCouponRepository.save(
          UserCoupon.builder()
              .user(user)
              .coupon(coupon)
              .validUntil(coupon.getValidUntil())
              .build());
    }

    // 초대받은 친구에게 초대 전용 쿠폰 발급
    if (referredBy != null) {
      couponRepository
          .findByCouponCode(INVITEE_COUPON_CODE)
          .filter(c -> Boolean.TRUE.equals(c.getIsActive()))
          .filter(c -> !userCouponRepository.existsByUserIdAndCouponId(user.getId(), c.getId()))
          .ifPresent(
              c ->
                  userCouponRepository.save(
                      UserCoupon.builder()
                          .user(user)
                          .coupon(c)
                          .validUntil(c.getValidUntil())
                          .build()));
    }

    String accessToken =
        jwtTokenProvider.createAccessToken(
            user.getId(), user.getEmail(), user.getRole(), user.getSignupCompleted());
    String refreshToken = jwtTokenProvider.createRefreshToken(user.getId());
    user.setRefreshToken(refreshToken);
    userRepository.save(user);

    return AuthResponse.builder()
        .accessToken(accessToken)
        .refreshToken(refreshToken)
        .user(toAuthUserResponse(user))
        .referralWarning(referralWarning)
        .build();
  }

  @Transactional
  public AuthResponse login(LoginRequest request) {
    // 활성 row 가 있으면 그것을, 없으면 가장 최근 탈퇴 row (USER_DELETED 메시지 안내용).
    // findByProviderAndProviderId(필터 없음) 은 같은 소셜계정에 ghost 탈퇴 row 가 누적된 경우
    // NonUniqueResultException 을 일으키므로 사용 금지.
    User user =
        userRepository
            .findByProviderAndProviderIdAndDeletedFalse(
                request.getProvider(), request.getProviderId())
            .or(
                () ->
                    userRepository
                        .findFirstByProviderAndProviderIdAndDeletedTrueOrderByDeletedAtDesc(
                            request.getProvider(), request.getProviderId()))
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));

    if (user.getDeleted()) {
      throw new CustomException(ErrorCode.USER_DELETED);
    }

    // 관리자 직권 정지 — 휴면과 달리 재로그인으로 풀리지 않는다. 관리자가 활성화해야 함.
    if (user.getStatus() == com.zette.backend.domain.v1.user.entity.UserStatus.SUSPENDED) {
      throw new CustomException(ErrorCode.USER_SUSPENDED);
    }

    // 휴면 자동 해제 — 재로그인 자체를 복구 의사로 간주.
    boolean dormancyRestored = false;
    if (user.getStatus() == com.zette.backend.domain.v1.user.entity.UserStatus.DORMANT) {
      user.setStatus(com.zette.backend.domain.v1.user.entity.UserStatus.ACTIVE);
      user.setDormancyNoticeSentAt(null);
      dormancyRestored = true;
    }

    user.setLastLoginAt(LocalDateTime.now());
    String accessToken =
        jwtTokenProvider.createAccessToken(
            user.getId(), user.getEmail(), user.getRole(), user.getSignupCompleted());
    String refreshToken = jwtTokenProvider.createRefreshToken(user.getId());
    user.setRefreshToken(refreshToken);
    userRepository.save(user);

    return AuthResponse.builder()
        .accessToken(accessToken)
        .refreshToken(refreshToken)
        .user(toAuthUserResponse(user))
        .dormancyRestored(dormancyRestored)
        .build();
  }

  /** RefreshToken 검증 후 AccessToken 재발급 (DB 저장값과 일치 여부 확인) */
  public RefreshResponse refresh(String refreshToken) {
    if (!jwtTokenProvider.validateToken(refreshToken)) {
      throw new CustomException(ErrorCode.INVALID_REFRESH_TOKEN);
    }
    Long userId = jwtTokenProvider.getUserIdFromToken(refreshToken);
    User user =
        userRepository
            .findById(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.INVALID_REFRESH_TOKEN));

    // DB에 저장된 refreshToken과 비교 (탈퇴/재로그인 시 무효화)
    if (!refreshToken.equals(user.getRefreshToken())) {
      throw new CustomException(ErrorCode.INVALID_REFRESH_TOKEN);
    }

    String accessToken =
        jwtTokenProvider.createAccessToken(
            user.getId(), user.getEmail(), user.getRole(), user.getSignupCompleted());
    return RefreshResponse.builder()
        .accessToken(accessToken)
        .expiresIn(jwtTokenProvider.getAccessTokenExpirationMs() / 1000)
        .build();
  }

  @Transactional
  public void logout(Long userId) {
    userRepository
        .findById(userId)
        .ifPresent(
            user -> {
              user.setRefreshToken(null);
              userRepository.save(user);
            });
  }

  public FindAccountResponse findAccount(FindAccountRequest request) {
    smsService.validateVerifyToken(request.getVerifyToken());

    return userRepository
        .findByPhoneAndDeletedFalse(request.getPhone())
        .map(
            user ->
                FindAccountResponse.builder()
                    .exists(true)
                    .provider(user.getProvider())
                    .email(MaskingUtil.maskEmail(user.getEmail()))
                    .createdAt(user.getCreatedAt())
                    .build())
        .orElse(FindAccountResponse.builder().exists(false).message("가입된 계정이 없습니다.").build());
  }

  private AuthUserResponse toAuthUserResponse(User user) {
    return new AuthUserResponse(
        user.getId(),
        user.getEmail(),
        user.getName(),
        user.getPhone(),
        user.getProvider(),
        user.getPointBalance(),
        user.getReferralCode(),
        user.getSignupCompleted(),
        user.getCreatedAt(),
        user.getLastLoginAt());
  }

  private String generateReferralCode() {
    String code;
    do {
      code = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
    } while (userRepository.countByReferralCode(code) > 0);
    return code;
  }

  private LocalDate parseBirth(String birth) {
    if (birth == null || birth.isBlank()) {
      return null;
    }
    try {
      return LocalDate.parse(birth);
    } catch (Exception e) {
      return null;
    }
  }
}
