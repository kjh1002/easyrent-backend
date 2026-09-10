package com.easyrent.backend.domain.v1.auth.client;

import com.easyrent.backend.domain.v1.auth.dto.oauth.SocialUserInfo;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;

/** 카카오 OAuth 토큰 교환 및 사용자 정보 조회 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KakaoOAuthClient implements OAuthClient {

  private static final String TOKEN_URL = "https://kauth.kakao.com/oauth/token";
  private static final String USER_INFO_URL = "https://kapi.kakao.com/v2/user/me";
  private static final String PROVIDER = "KAKAO";

  @Value("${kakao.oauth.client-id}")
  private String clientId;

  private final WebClient.Builder webClientBuilder;
  private final ObjectMapper objectMapper;

  @Override
  public String exchangeToken(String code, String redirectUri) {
    MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
    formData.add("grant_type", "authorization_code");
    formData.add("client_id", clientId);
    formData.add("redirect_uri", redirectUri);
    formData.add("code", code);

    try {
      String body =
          webClientBuilder
              .build()
              .post()
              .uri(TOKEN_URL)
              .contentType(MediaType.APPLICATION_FORM_URLENCODED)
              .body(BodyInserters.fromFormData(formData))
              .retrieve()
              .bodyToMono(String.class)
              .block();

      JsonNode response = body != null ? objectMapper.readTree(body) : null;
      if (response == null || !response.has("access_token")) {
        log.warn("카카오 토큰 교환 실패: access_token 없음");
        throw new CustomException(ErrorCode.OAUTH_FAILED);
      }
      return response.get("access_token").asText();
    } catch (CustomException e) {
      throw e;
    } catch (Exception e) {
      log.warn("카카오 토큰 교환 실패: {}", e.getMessage());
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

      JsonNode response = body != null ? objectMapper.readTree(body) : null;
      if (response == null || !response.has("id")) {
        log.warn("카카오 사용자 정보 조회 실패: id 없음");
        throw new CustomException(ErrorCode.OAUTH_FAILED);
      }

      String providerId = String.valueOf(response.get("id").asLong());
      String email = null;
      String name = null;
      String phone = null;
      LocalDate birthDate = null;

      JsonNode kakaoAccount = response.get("kakao_account");
      if (kakaoAccount != null) {
        if (kakaoAccount.has("email")) {
          email = kakaoAccount.get("email").asText(null);
        }
        if (kakaoAccount.has("name")) {
          name = kakaoAccount.get("name").asText(null);
        }
        if (kakaoAccount.has("phone_number")) {
          phone = normalizePhone(kakaoAccount.get("phone_number").asText(null));
        }
        if (kakaoAccount.has("birthyear") && kakaoAccount.has("birthday")) {
          String year = kakaoAccount.get("birthyear").asText(null);
          String mmdd = kakaoAccount.get("birthday").asText(null);
          if (year != null && mmdd != null && mmdd.length() == 4) {
            birthDate = parseBirth(year + "-" + mmdd.substring(0, 2) + "-" + mmdd.substring(2));
          }
        }
      }

      // 프로필 닉네임 (이름 없을 때 fallback)
      if (name == null && kakaoAccount != null && kakaoAccount.has("profile")) {
        JsonNode profile = kakaoAccount.get("profile");
        if (profile != null && profile.has("nickname")) {
          name = profile.get("nickname").asText(null);
        }
      }

      // 이메일 필수 - 없으면 providerId 기반 임시 이메일
      if (email == null || email.isBlank()) {
        email = providerId + "@kakao.easyrent.local";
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
      log.warn("카카오 사용자 정보 조회 실패: {}", e.getMessage());
      throw new CustomException(ErrorCode.OAUTH_FAILED);
    }
  }

  private String normalizePhone(String phone) {
    if (phone == null || phone.isBlank()) return null;
    return phone.replaceAll("[^0-9]", "");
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
