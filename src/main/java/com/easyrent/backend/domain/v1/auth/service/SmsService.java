package com.easyrent.backend.domain.v1.auth.service;

import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.security.JwtTokenProvider;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

/** SMS 인증번호 발송/검증 (Redis 저장, 60초 rate limit) */
@Slf4j
@Service
@RequiredArgsConstructor
public class SmsService {

  private static final String SMS_VERIFY_PREFIX = "sms:verify:";
  private static final String SMS_RATE_LIMIT_PREFIX = "sms:ratelimit:";
  private static final String SMS_ATTEMPT_PREFIX = "sms:attempts:";
  private static final int CODE_EXPIRATION_SECONDS = 300;
  private static final int RATE_LIMIT_SECONDS = 60;
  private static final int MAX_VERIFY_ATTEMPTS = 5;

  private final RedisTemplate<String, String> redisTemplate;
  private final JwtTokenProvider jwtTokenProvider;
  private final SmsSender smsSender;

  /** 6자리 인증번호 생성 후 Redis 저장 (300초 만료, 5초 rate limit) */
  public Map<String, Object> sendVerificationCode(String phone) {
    // Redis rate limit 키로 5초 내 재요청 차단 (1분 재전송 방지는 프론트에서 처리)
    String rateLimitKey = SMS_RATE_LIMIT_PREFIX + phone;
    if (Boolean.TRUE.equals(redisTemplate.hasKey(rateLimitKey))) {
      Map<String, Object> errorData = new HashMap<>();
      errorData.put("retryAfter", RATE_LIMIT_SECONDS);
      throw new CustomException(ErrorCode.TOO_MANY_REQUESTS, errorData);
    }

    String code = generateVerificationCode();
    String verifyKey = SMS_VERIFY_PREFIX + phone;
    // Redis에 인증번호 저장 (180초 TTL) - DB 대신 사용하는 이유: 임시 데이터, 빠른 만료
    redisTemplate.opsForValue().set(verifyKey, code, CODE_EXPIRATION_SECONDS, TimeUnit.SECONDS);
    redisTemplate.opsForValue().set(rateLimitKey, "1", RATE_LIMIT_SECONDS, TimeUnit.SECONDS);
    // 새 코드 발급 시 이전 검증 시도 횟수 초기화
    redisTemplate.delete(SMS_ATTEMPT_PREFIX + phone);

    // 실제 문자 발송 (Solapi 등 외부 서비스)
    smsSender.sendVerificationCode(phone, code);

    log.info("SMS verification code generated for {}", maskPhone(phone));

    Map<String, Object> result = new HashMap<>();
    result.put("message", "인증번호가 발송되었습니다.");
    result.put("expiresIn", CODE_EXPIRATION_SECONDS);
    return result;
  }

  /** Redis 저장 인증번호 검증 후 verifyToken(JWT) 발급 */
  public Map<String, Object> verifyCode(String phone, String code) {
    String verifyKey = SMS_VERIFY_PREFIX + phone;
    String storedCode = redisTemplate.opsForValue().get(verifyKey);

    // Redis에 없으면 만료 또는 미발송
    if (storedCode == null) {
      Map<String, Object> errorData = new HashMap<>();
      errorData.put("expiredAt", null);
      throw new CustomException(ErrorCode.CODE_EXPIRED, errorData);
    }

    String attemptKey = SMS_ATTEMPT_PREFIX + phone;
    if (!storedCode.equals(code)) {
      Long attempts = redisTemplate.opsForValue().increment(attemptKey);
      if (attempts != null && attempts == 1L) {
        redisTemplate.expire(attemptKey, CODE_EXPIRATION_SECONDS, TimeUnit.SECONDS);
      }
      if (attempts != null && attempts >= MAX_VERIFY_ATTEMPTS) {
        // 시도 횟수 초과 → 코드 무효화 후 재요청 강제 (무차별 대입 차단)
        redisTemplate.delete(verifyKey);
        redisTemplate.delete(attemptKey);
        throw new CustomException(ErrorCode.SMS_TOO_MANY_ATTEMPTS);
      }
      throw new CustomException(ErrorCode.INVALID_CODE);
    }

    // 검증 성공 시 Redis 키 삭제 (1회용) + 시도 카운터 정리
    redisTemplate.delete(verifyKey);
    redisTemplate.delete(attemptKey);

    String verifyToken = jwtTokenProvider.createVerifyToken(phone);

    Map<String, Object> result = new HashMap<>();
    result.put("verified", true);
    result.put("verifyToken", verifyToken);
    result.put("expiresIn", 600);
    return result;
  }

  /** verifyToken(JWT) 유효성 검증 — 서명·만료에 더해 VERIFY 타입만 허용 (ACCESS 토큰으로 SMS 인증 우회 차단) */
  public void validateVerifyToken(String verifyToken) {
    if (verifyToken == null
        || !jwtTokenProvider.validateToken(verifyToken)
        || !jwtTokenProvider.isVerifyToken(verifyToken)) {
      throw new CustomException(ErrorCode.INVALID_VERIFY_TOKEN);
    }
  }

  public String getPhoneFromVerifyToken(String verifyToken) {
    return jwtTokenProvider.getPhoneFromVerifyToken(verifyToken);
  }

  private String generateVerificationCode() {
    Random random = new Random();
    int code = 100000 + random.nextInt(900000);
    return String.valueOf(code);
  }

  private String maskPhone(String phone) {
    if (phone == null || phone.length() < 8) {
      return "***";
    }
    return phone.substring(0, 3) + "-****-" + phone.substring(phone.length() - 4);
  }
}
