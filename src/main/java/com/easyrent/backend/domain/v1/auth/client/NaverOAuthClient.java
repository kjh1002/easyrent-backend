package com.easyrent.backend.domain.v1.auth.client;

import com.easyrent.backend.domain.v1.auth.dto.oauth.SocialUserInfo;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

/** 네이버 OAuth 토큰 교환 및 사용자 정보 조회 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NaverOAuthClient implements OAuthClient {

  private static final String TOKEN_URL = "https://nid.naver.com/oauth2.0/token";
  private static final String USER_INFO_URL = "https://openapi.naver.com/v1/nid/me";
  private static final String PROVIDER = "NAVER";

  @Value("${naver.oauth.client-id}")
  private String clientId;

  @Value("${naver.oauth.client-secret}")
  private String clientSecret;

  private final WebClient.Builder webClientBuilder;
  private final ObjectMapper objectMapper;

  @Override
  public String exchangeToken(String code, String redirectUri) {
    try {
      String encodedRedirectUri = URLEncoder.encode(redirectUri, StandardCharsets.UTF_8);
      String uri =
          TOKEN_URL
              + "?grant_type=authorization_code"
              + "&client_id="
              + clientId
              + "&client_secret="
              + clientSecret
              + "&redirect_uri="
              + encodedRedirectUri
              + "&code="
              + code;

      // 네이버 토큰 API: Content-Type은 form-urlencoded지만 본문은 JSON
      // bodyToMono(String)으로 받아 수동 JSON 파싱
      String body =
          webClientBuilder.build().get().uri(uri).retrieve().bodyToMono(String.class).block();

      if (body == null || body.isBlank()) {
        log.warn("네이버 토큰 교환 실패: 응답 없음");
        throw new CustomException(ErrorCode.OAUTH_FAILED);
      }

      JsonNode response = objectMapper.readTree(body);
      if (response == null || !response.has("access_token")) {
        log.warn("네이버 토큰 교환 실패: access_token 없음, responseBody={}", body);
        throw new CustomException(ErrorCode.OAUTH_FAILED);
      }
      return response.get("access_token").asText();
    } catch (CustomException e) {
      throw e;
    } catch (Exception e) {
      log.warn("네이버 토큰 교환 실패: {}, responseBody may not be available", e.getMessage());
      throw new CustomException(ErrorCode.OAUTH_FAILED);
    }
  }

  @Override
  public SocialUserInfo fetchUserInfo(String accessToken) {
    try {
      String body =
          webClientBuilder
              .build()
              .get()
              .uri(USER_INFO_URL)
              .header("Authorization", "Bearer " + accessToken)
              .retrieve()
              .bodyToMono(String.class)
              .block();

      if (body == null || body.isBlank()) {
        log.warn("네이버 사용자 정보 조회 실패: 응답 없음");
        throw new CustomException(ErrorCode.OAUTH_FAILED);
      }

      JsonNode response = objectMapper.readTree(body);
      if (response == null || !response.has("response")) {
        log.warn("네이버 사용자 정보 조회 실패: response 없음, responseBody={}", body);
        throw new CustomException(ErrorCode.OAUTH_FAILED);
      }

      JsonNode res = response.get("response");
      String providerId = res.has("id") ? res.get("id").asText() : null;
      if (providerId == null || providerId.isBlank()) {
        throw new CustomException(ErrorCode.OAUTH_FAILED);
      }

      String email = res.has("email") ? res.get("email").asText(null) : null;
      String name = res.has("name") ? res.get("name").asText(null) : null;
      if (name == null && res.has("nickname")) {
        name = res.get("nickname").asText(null);
      }
      String phone = res.has("mobile") ? res.get("mobile").asText(null) : null;
      if (phone != null) {
        phone = phone.replaceAll("[^0-9]", "");
      }
      LocalDate birthDate = null;
      if (res.has("birthyear") && res.has("birthday")) {
        String year = res.get("birthyear").asText(null);
        String day = res.get("birthday").asText(null);
        if (year != null && day != null) {
          birthDate = parseBirth(year + "-" + day);
        }
      }

      // 이메일 필수 - 없으면 providerId 기반 임시 이메일
      if (email == null || email.isBlank()) {
        email = providerId + "@naver.easyrent.local";
      }

      return SocialUserInfo.builder()
          .provider(PROVIDER)
          .providerId(providerId)
          .email(email)
          .name(name)
          .phone(phone)
          .birthDate(birthDate)
          .build();
    } catch (CustomException e) {
      throw e;
    } catch (Exception e) {
      log.warn("네이버 사용자 정보 조회 실패: {}", e.getMessage());
      throw new CustomException(ErrorCode.OAUTH_FAILED);
    }
  }

  private LocalDate parseBirth(String birth) {
    if (birth == null || birth.isBlank()) return null;
    try {
      return LocalDate.parse(birth);
    } catch (Exception e) {
      return null;
    }
  }
}
