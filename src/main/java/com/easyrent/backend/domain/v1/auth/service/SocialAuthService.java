package com.easyrent.backend.domain.v1.auth.service;

import com.easyrent.backend.domain.v1.auth.client.KakaoOAuthClient;
import com.easyrent.backend.domain.v1.auth.client.NaverOAuthClient;
import com.easyrent.backend.domain.v1.auth.client.OAuthClient;
import com.easyrent.backend.domain.v1.auth.dto.oauth.SocialUserInfo;
import com.easyrent.backend.domain.v1.auth.dto.response.AuthResponse;
import com.easyrent.backend.domain.v1.auth.dto.response.AuthUserResponse;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.security.JwtTokenProvider;
import com.easyrent.backend.global.util.TokenHashUtil;
import java.time.LocalDateTime;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.util.UriComponentsBuilder;

/** 소셜 로그인(카카오/네이버) OAuth 콜백 처리 - 토큰 교환, 사용자 정보 조회, 로그인/회원가입, JWT 발급 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SocialAuthService {

  private static final int NEW_USER_POINTS = 1000;

  private final KakaoOAuthClient kakaoOAuthClient;
  private final NaverOAuthClient naverOAuthClient;
  private final UserRepository userRepository;
  private final JwtTokenProvider jwtTokenProvider;
  private final Environment environment;

  @Value("${kakao.oauth.redirect-uri-prod}")
  private String kakaoRedirectUriProd;

  @Value("${kakao.oauth.redirect-uri-local}")
  private String kakaoRedirectUriLocal;

  @Value("${naver.oauth.redirect-uri-prod}")
  private String naverRedirectUriProd;

  @Value("${naver.oauth.redirect-uri-local}")
  private String naverRedirectUriLocal;

  @Value("${easyrent.frontend.redirect-uri-prod}")
  private String frontendRedirectUriProd;

  @Value("${easyrent.frontend.redirect-uri-local}")
  private String frontendRedirectUriLocal;

  @Value("${kakao.oauth.client-id}")
  private String kakaoClientId;

  @Value("${naver.oauth.client-id}")
  private String naverClientId;

  // ── 화이트라벨(멀티 도메인) 지원 ────────────────────────────────────────────
  // 콤마구분 base URL 목록. 비어있으면 기능 OFF(단일 도메인 동작).
  // 예: whitelabel.base-urls=https://easyrent.example.com
  // 되돌리기: 이 값을 비우면 즉시 비활성(코드 변경 불필요).
  @Value("${whitelabel.base-urls:}")
  private String whitelabelBaseUrlsRaw;

  /**
   * OAuth 콜백 처리: code → access_token → 사용자 정보 → 로그인/회원가입 → JWT 발급
   *
   * @param provider KAKAO 또는 NAVER
   * @param code 인가 코드
   * @return AuthResponse (accessToken, refreshToken, user)
   */
  @Transactional
  public AuthResponse processOAuthCallback(String provider, String code, String host) {
    if (code == null || code.isBlank()) {
      throw new CustomException(ErrorCode.OAUTH_FAILED);
    }

    OAuthClient oauthClient = getOAuthClient(provider);
    // 토큰 교환의 redirect_uri 는 authorize 때와 동일해야 함 → 콜백 호스트로 동일 테넌트 도출.
    String redirectUri = getRedirectUri(provider, host);

    // 1. code → access_token 교환
    String accessToken = oauthClient.exchangeToken(code, redirectUri);

    // 2. access_token으로 사용자 정보 조회
    SocialUserInfo socialUserInfo = oauthClient.fetchUserInfo(accessToken);

    // 3. provider+providerId 로 사용자 매칭. 1인 1 row 원칙:
    //   - 활성 row 있으면 → 그대로 로그인 (DORMANT 자동 해제는 4단계)
    //   - 탈퇴 row 있으면 → 재활성화 (createUser 신규 row 생성 X)
    //   - 둘 다 없으면 → 신규 createUser
    // 30일 복구 윈도우 정책은 폐지. 즉시 재가입 허용, 어뷰징은 referralWarning + 신규
    // 가입 보너스 차단으로 방어.
    String socialProvider = socialUserInfo.getProvider();
    String socialProviderId = socialUserInfo.getProviderId();

    User user =
        userRepository
            .findByProviderAndProviderIdAndDeletedFalse(socialProvider, socialProviderId)
            .orElseGet(
                () ->
                    userRepository
                        .findFirstByProviderAndProviderIdAndDeletedTrueOrderByDeletedAtDesc(
                            socialProvider, socialProviderId)
                        .map(existing -> reactivateUser(existing, socialUserInfo))
                        .orElseGet(() -> createUser(socialUserInfo)));

    // 3-1. 관리자 직권 정지 — 휴면과 달리 재로그인으로 풀리지 않는다. 관리자가 활성화해야 함.
    if (user.getStatus() == com.easyrent.backend.domain.v1.user.entity.UserStatus.SUSPENDED) {
      throw new CustomException(ErrorCode.USER_SUSPENDED);
    }

    // 4. 휴면 자동 해제 — 로그인 시도 자체를 복구 의사로 간주 (별도 본인인증 생략).
    boolean dormancyRestored = false;
    if (user.getStatus() == com.easyrent.backend.domain.v1.user.entity.UserStatus.DORMANT) {
      user.setStatus(com.easyrent.backend.domain.v1.user.entity.UserStatus.ACTIVE);
      user.setDormancyNoticeSentAt(null);
      dormancyRestored = true;
    }

    // 4-1. 소셜 정보 백필 — 첫 가입 시 누락된 name/email 이 비어있고 소셜이 값을
    //     보내주면 채워준다. 네이버/카카오 개발자 콘솔의 scope 변경이 사후 반영되는 케이스.
    if ((user.getName() == null || user.getName().isBlank())
        && socialUserInfo.getName() != null
        && !socialUserInfo.getName().isBlank()) {
      user.setName(socialUserInfo.getName());
    }
    if ((user.getEmail() == null || user.getEmail().isBlank())
        && socialUserInfo.getEmail() != null
        && !socialUserInfo.getEmail().isBlank()) {
      user.setEmail(socialUserInfo.getEmail());
    }
    if (user.getBirthDate() == null && socialUserInfo.getBirthDate() != null) {
      user.setBirthDate(socialUserInfo.getBirthDate());
    }
    log.info(
        "[OAuth] provider={} userId={} 소셜 응답 nameBlank={} emailBlank={}",
        socialProvider,
        user.getId(),
        socialUserInfo.getName() == null || socialUserInfo.getName().isBlank(),
        socialUserInfo.getEmail() == null || socialUserInfo.getEmail().isBlank());

    // 5. 로그인 처리 (lastLoginAt, refreshToken 갱신)
    user.setLastLoginAt(LocalDateTime.now());
    String jwtAccessToken =
        jwtTokenProvider.createAccessToken(
            user.getId(), user.getEmail(), user.getRole(), user.getSignupCompleted());
    String jwtRefreshToken = jwtTokenProvider.createRefreshToken(user.getId());
    user.setRefreshToken(TokenHashUtil.sha256Hex(jwtRefreshToken)); // 원문 대신 SHA-256 해시 저장
    userRepository.save(user);

    // 토큰/PII 는 남기지 않는다 — 누가(userId) 어떤 소셜로 언제 로그인했는지만.
    log.info(
        "[AUTH] login_success userId={} provider={} signupCompleted={} dormancyRestored={}",
        user.getId(),
        socialProvider,
        user.getSignupCompleted(),
        dormancyRestored);

    return AuthResponse.builder()
        .dormancyRestored(dormancyRestored)
        .accessToken(jwtAccessToken)
        .refreshToken(jwtRefreshToken)
        .user(toAuthUserResponse(user))
        .build();
  }

  /** 프로필(prod/local)에 따른 프론트 리다이렉트 URL 반환 (기존 호출 호환용). */
  public String getFrontendRedirectUri() {
    return getFrontendRedirectUri(null);
  }

  /** 로그인 후 돌아갈 프론트 URL. 등록된 대체 호스트면 그 도메인으로, 아니면 기본값. */
  public String getFrontendRedirectUri(String host) {
    if (!isProdProfile()) return frontendRedirectUriLocal;
    String wl = matchWhitelabelBase(host);
    return wl != null ? wl : frontendRedirectUriProd;
  }

  private OAuthClient getOAuthClient(String provider) {
    return switch (provider.toUpperCase()) {
      case "KAKAO" -> kakaoOAuthClient;
      case "NAVER" -> naverOAuthClient;
      default -> throw new CustomException(ErrorCode.INVALID_PROVIDER);
    };
  }

  private String getRedirectUri(String provider) {
    return getRedirectUri(provider, null);
  }

  /**
   * OAuth 콜백(redirect_uri). 화이트라벨 호스트면 그 도메인의 콜백 경로를 사용 — 콜백을 그 도메인에서 받아야 인증 쿠키가 그 도메인에 박힌다. 매칭 안
   * 되면 기본값 사용.
   */
  private String getRedirectUri(String provider, String host) {
    if (!isProdProfile()) {
      return switch (provider.toUpperCase()) {
        case "KAKAO" -> kakaoRedirectUriLocal;
        case "NAVER" -> naverRedirectUriLocal;
        default -> throw new CustomException(ErrorCode.INVALID_PROVIDER);
      };
    }
    String wl = matchWhitelabelBase(host);
    if (wl != null) {
      String p =
          switch (provider.toUpperCase()) {
            case "KAKAO" -> "kakao";
            case "NAVER" -> "naver";
            default -> throw new CustomException(ErrorCode.INVALID_PROVIDER);
          };
      return wl + "/login/oauth2/code/" + p + "/callback";
    }
    return switch (provider.toUpperCase()) {
      case "KAKAO" -> kakaoRedirectUriProd;
      case "NAVER" -> naverRedirectUriProd;
      default -> throw new CustomException(ErrorCode.INVALID_PROVIDER);
    };
  }

  /** 요청 호스트가 등록된 대체 base URL 에 속하면 그 base 반환, 아니면 null(기본). */
  private String matchWhitelabelBase(String host) {
    if (host == null
        || host.isBlank()
        || whitelabelBaseUrlsRaw == null
        || whitelabelBaseUrlsRaw.isBlank()) {
      return null;
    }
    String h = host.toLowerCase();
    for (String base : whitelabelBaseUrlsRaw.split(",")) {
      String b = base.trim();
      if (b.isEmpty()) continue;
      String bHost = b.replaceFirst("^https?://", "").replaceFirst("/.*$", "").toLowerCase();
      if (h.equals(bHost) || h.endsWith("." + bHost)) return b;
    }
    return null;
  }

  private boolean isProdProfile() {
    return java.util.Arrays.asList(environment.getActiveProfiles()).contains("prod");
  }

  /**
   * OAuth 인증 URL 반환 - 프론트에서 해당 URL로 리다이렉트하면 카카오/네이버 로그인 페이지로 이동
   *
   * @param provider KAKAO 또는 NAVER
   * @return 인증 URL
   */
  public String getOAuthAuthorizeUrl(String provider, String host) {
    String redirectUri = getRedirectUri(provider, host);
    return switch (provider.toUpperCase()) {
      case "KAKAO" ->
          UriComponentsBuilder.fromUriString("https://kauth.kakao.com/oauth/authorize")
              .queryParam("response_type", "code")
              .queryParam("client_id", kakaoClientId)
              .queryParam("redirect_uri", redirectUri)
              .queryParam("scope", "account_email,name,phone_number,birthyear,birthday")
              .build()
              .toUriString();
      case "NAVER" ->
          UriComponentsBuilder.fromUriString("https://nid.naver.com/oauth2.0/authorize")
              .queryParam("response_type", "code")
              .queryParam("client_id", naverClientId)
              .queryParam("redirect_uri", redirectUri)
              .queryParam("state", UUID.randomUUID().toString())
              .build()
              .toUriString();
      default -> throw new CustomException(ErrorCode.INVALID_PROVIDER);
    };
  }

  private User createUser(SocialUserInfo socialUserInfo) {
    String referralCode;
    do {
      referralCode = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
    } while (userRepository.countByReferralCode(referralCode) > 0);

    // 회원식별코드 생성: 카카오=K+5자리, 네이버=N+5자리 (영숫자 혼합)
    String memberCode = generateMemberCode(socialUserInfo.getProvider());

    User user =
        User.builder()
            .email(socialUserInfo.getEmail())
            .name(socialUserInfo.getName())
            .birthDate(socialUserInfo.getBirthDate())
            .provider(socialUserInfo.getProvider())
            .providerId(socialUserInfo.getProviderId())
            .referralCode(referralCode)
            .build();
    user.setMemberCode(memberCode);
    // 초기 잔액은 0. 신규 가입 보너스(1000)는 AuthService.signup 에서 내역과 함께 단독 지급된다.
    // (여기서 NEW_USER_POINTS 를 또 설정하면 잔액 2000/내역 1000 으로 이중지급됨)
    user.setPointBalance(0);
    return userRepository.save(user);
  }

  /**
   * 탈퇴 row 를 재활성화. id 와 member_code 는 유지(고유 식별자 영속), 그 외 PII/잔액/추천코드는 재가입 시 다시 채워질 값으로 리셋. 재가입
   * 보너스(NEW_USER_POINTS) 는 AuthService.signup 의 isReturningUser 분기에서 차단되므로 여기서는 0 으로 초기화.
   *
   * <p>WithdrawalLog 는 user_id 그대로 매달려 있어 "재가입자" 판정의 단일 소스로 활용.
   */
  private User reactivateUser(User existing, SocialUserInfo socialUserInfo) {
    String newReferralCode;
    do {
      newReferralCode = UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase();
    } while (userRepository.countByReferralCode(newReferralCode) > 0);

    existing.setDeleted(false);
    existing.setStatus(com.easyrent.backend.domain.v1.user.entity.UserStatus.ACTIVE);
    existing.setDeletedAt(null);
    existing.setWithdrawalReason(null);
    existing.setSignupCompleted(false);
    existing.setEmail(socialUserInfo.getEmail());
    existing.setName(socialUserInfo.getName());
    existing.setBirthDate(socialUserInfo.getBirthDate());
    existing.setPhone(null);
    existing.setDisplayName(null);
    existing.setReferralCode(newReferralCode);
    existing.setReferredBy(null);
    existing.setPointBalance(0);
    existing.setRefreshToken(null);
    existing.setDeviceToken(null);
    existing.setDormancyNoticeSentAt(null);
    // 알림 설정 기본값 복원 (탈퇴 시 false 로 끔)
    existing.setNotificationPayment3days(true);
    existing.setNotificationPayment1day(true);
    existing.setNotificationPaymentComplete(true);
    existing.setNotificationPaymentFail(true);
    existing.setNotificationPaymentChange(true);
    existing.setNotificationCouponExpire(false);
    existing.setNotificationEvent(false);
    existing.setNotificationAnnouncement(true);
    existing.setNotificationMarketing(false);
    existing.setMarketingAgreedAt(null);
    existing.setMarketingReconfirmNoticeSentAt(null);
    return userRepository.save(existing);
  }

  /** 회원식별코드 생성: provider 첫 글자 + 5자리 영숫자 (예: K4a9F2, Na3Bc) */
  private String generateMemberCode(String provider) {
    String prefix =
        switch (provider.toUpperCase()) {
          case "KAKAO" -> "K";
          case "NAVER" -> "N";
          default -> "Z";
        };
    String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789";
    java.security.SecureRandom random = new java.security.SecureRandom();
    String code;
    do {
      StringBuilder sb = new StringBuilder(prefix);
      for (int i = 0; i < 5; i++) {
        sb.append(chars.charAt(random.nextInt(chars.length())));
      }
      code = sb.toString();
    } while (userRepository.existsByMemberCode(code));
    return code;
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
}
