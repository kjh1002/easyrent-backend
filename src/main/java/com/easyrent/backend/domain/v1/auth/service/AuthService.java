package com.easyrent.backend.domain.v1.auth.service;

import com.easyrent.backend.domain.v1.auth.dto.request.FindAccountRequest;
import com.easyrent.backend.domain.v1.auth.dto.request.SignupRequest;
import com.easyrent.backend.domain.v1.auth.dto.response.AuthResponse;
import com.easyrent.backend.domain.v1.auth.dto.response.AuthUserResponse;
import com.easyrent.backend.domain.v1.auth.dto.response.FindAccountResponse;
import com.easyrent.backend.domain.v1.auth.dto.response.RefreshResponse;
import com.easyrent.backend.domain.v1.coupon.entity.Coupon;
import com.easyrent.backend.domain.v1.coupon.entity.Coupon.DiscountType;
import com.easyrent.backend.domain.v1.coupon.entity.UserCoupon;
import com.easyrent.backend.domain.v1.coupon.repository.CouponRepository;
import com.easyrent.backend.domain.v1.coupon.repository.UserCouponRepository;
import com.easyrent.backend.domain.v1.point.entity.Point.PointType;
import com.easyrent.backend.domain.v1.point.service.PointService;
import com.easyrent.backend.domain.v1.terms.entity.TermsAgreement;
import com.easyrent.backend.domain.v1.terms.entity.TermsUser;
import com.easyrent.backend.domain.v1.terms.repository.TermsAgreementRepository;
import com.easyrent.backend.domain.v1.terms.repository.TermsUserRepository;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.domain.v1.user.repository.WithdrawalLogRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.security.JwtTokenProvider;
import com.easyrent.backend.global.util.MaskingUtil;
import com.easyrent.backend.global.util.TokenHashUtil;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.Period;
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
  private static final int MIN_SIGNUP_AGE = 19; // 가입 가능 최소 만 나이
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
  private final com.easyrent.backend.domain.v1.user.service.PhoneHmacService phoneHmacService;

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

    // Tier 1b: Cross-social 탈퇴 이력 — 다른 user_id 의 WithdrawalLog 에 같은 폰(HMAC) → 차단.
    //   (네이버로 가입·탈퇴 후 카카오로 우회 재가입 시도) 탐지는 원본 phone 이 아닌 phoneHmac 으로 하므로
    //   원본 PII 를 파기한 뒤에도 동작한다.
    if (withdrawalLogRepository.existsByPhoneHmacAndUser_IdNot(phoneHmacService.hmac(phone), userId)
        || withdrawalLogRepository.existsByPhoneAndUser_IdNot(phone, userId)) {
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

    // 생일은 소셜이 제공한 값을 우선 신뢰(클라이언트 위조 방지). 소셜 미제공 시에만 입력값 사용.
    LocalDate birthDate =
        user.getBirthDate() != null ? user.getBirthDate() : parseBirth(request.getBirth());
    if (birthDate == null) {
      throw new CustomException(ErrorCode.INVALID_INPUT);
    }
    if (isMinor(birthDate)) {
      throw new CustomException(ErrorCode.MINOR_NOT_ALLOWED);
    }

    user.setName(request.getName());
    user.setPhone(phone);
    user.setBirthDate(birthDate);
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
    user.setRefreshToken(TokenHashUtil.sha256Hex(refreshToken)); // 원문 대신 SHA-256 해시 저장
    userRepository.save(user);

    // 이름/전화번호 등 평문 PII 와 토큰은 남기지 않는다 — 식별자와 분기 결과만.
    log.info(
        "[AUTH] signup_completed userId={} provider={} returningUser={} referred={} referralWarning={}",
        user.getId(),
        user.getProvider(),
        isReturningUser,
        referredBy != null,
        referralWarning != null);

    return AuthResponse.builder()
        .accessToken(accessToken)
        .refreshToken(refreshToken)
        .user(toAuthUserResponse(user))
        .referralWarning(referralWarning)
        .build();
  }

  /**
   * RefreshToken 검증 후 AccessToken 재발급 + refresh token 회전(rotation).
   *
   * <p>클라가 준 원문을 SHA-256 해시해 DB 저장값과 비교. 불일치(만료/재로그인/탈취·재사용) 시 저장된 토큰을 즉시 클리어(전 세션 무효화)하고 401. 성공 시
   * 새 refresh token 을 발급(회전)해 새 해시를 저장하고, 새 원문을 응답에 담아 반환한다.
   *
   * <p>주의: @Transactional 을 붙이지 않는다. 불일치 시 클리어 저장(userRepository.save)이 예외로 롤백되면 안 되기 때문. 각 save 는
   * 자체 트랜잭션으로 즉시 커밋된다.
   */
  public RefreshResponse refresh(String refreshToken) {
    if (!jwtTokenProvider.validateToken(refreshToken)) {
      throw new CustomException(ErrorCode.INVALID_REFRESH_TOKEN);
    }
    Long userId = jwtTokenProvider.getUserIdFromToken(refreshToken);
    User user =
        userRepository
            .findById(userId)
            .orElseThrow(() -> new CustomException(ErrorCode.INVALID_REFRESH_TOKEN));

    // DB에 저장된 해시와 비교 (탈퇴/재로그인/탈취·재사용 시 무효화)
    String presentedHash = TokenHashUtil.sha256Hex(refreshToken);
    if (user.getRefreshToken() == null || !user.getRefreshToken().equals(presentedHash)) {
      // 재사용/탈취 방어: 불일치면 저장된 토큰을 클리어해 전 세션을 무효화한다.
      if (user.getRefreshToken() != null) {
        user.setRefreshToken(null);
        userRepository.save(user);
      }
      throw new CustomException(ErrorCode.INVALID_REFRESH_TOKEN);
    }

    // 회전(rotation): 새 refresh token 발급 → 새 해시 저장 (이전 토큰은 즉시 무효화됨).
    String newRefreshToken = jwtTokenProvider.createRefreshToken(user.getId());
    user.setRefreshToken(TokenHashUtil.sha256Hex(newRefreshToken));
    userRepository.save(user);

    String accessToken =
        jwtTokenProvider.createAccessToken(
            user.getId(), user.getEmail(), user.getRole(), user.getSignupCompleted());
    return RefreshResponse.builder()
        .accessToken(accessToken)
        .expiresIn(jwtTokenProvider.getAccessTokenExpirationMs() / 1000)
        .refreshToken(newRefreshToken)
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

  /** 만 나이 기준 미성년(가입 최소 나이 미만) 여부. */
  private boolean isMinor(LocalDate birthDate) {
    return Period.between(birthDate, LocalDate.now()).getYears() < MIN_SIGNUP_AGE;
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
