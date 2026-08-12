package com.easyrent.backend.domain.v1.notification.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.easyrent.backend.domain.v1.notification.dto.NotificationMessage;
import com.easyrent.backend.domain.v1.notification.entity.NotificationTemplate;
import com.easyrent.backend.domain.v1.notification.repository.NotificationTemplateRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 알림 템플릿 서비스 */
@Service
@RequiredArgsConstructor
@Slf4j
public class NotificationTemplateService {

  private final NotificationTemplateRepository templateRepository;
  private final ObjectMapper objectMapper;

  /**
   * 템플릿 코드로 활성화된 템플릿 조회
   *
   * @param templateCode 템플릿 코드
   * @return 활성화된 템플릿
   */
  @Transactional(readOnly = true)
  public NotificationTemplate getActiveTemplate(String templateCode) {
    return templateRepository
        .findByTemplateCodeAndIsActiveTrue(templateCode)
        .orElseThrow(() -> new CustomException(ErrorCode.TEMPLATE_NOT_FOUND));
  }

  /**
   * 변수 치환
   *
   * @param message 템플릿 메시지
   * @param variables 변수 맵
   * @return 치환된 메시지
   */
  public String replaceVariables(String message, Map<String, String> variables) {
    String result = message;
    if (variables != null) {
      for (Map.Entry<String, String> entry : variables.entrySet()) {
        result = result.replace("{" + entry.getKey() + "}", entry.getValue());
      }
    }
    return result;
  }

  /**
   * 템플릿으로 알림 메시지 생성
   *
   * @param templateCode 템플릿 코드
   * @param variables 변수 맵
   * @return 알림 메시지
   */
  @Transactional(readOnly = true)
  public NotificationMessage createMessage(String templateCode, Map<String, String> variables) {
    NotificationTemplate template = getActiveTemplate(templateCode);

    String title = replaceVariables(template.getTitle(), variables);
    String message = replaceVariables(template.getMessage(), variables);

    return new NotificationMessage(template.getNotificationType(), title, message);
  }

  /**
   * 사용 가능한 변수 목록 파싱
   *
   * @param availableVariables JSON 문자열
   * @return 변수 목록
   */
  public List<String> parseAvailableVariables(String availableVariables) {
    if (availableVariables == null || availableVariables.isBlank()) {
      return new ArrayList<>();
    }

    try {
      return objectMapper.readValue(availableVariables, new TypeReference<List<String>>() {});
    } catch (JsonProcessingException e) {
      log.error("Failed to parse available variables: {}", availableVariables, e);
      return new ArrayList<>();
    }
  }

  /**
   * 변수 목록을 JSON 문자열로 변환
   *
   * @param variables 변수 목록
   * @return JSON 문자열
   */
  public String serializeAvailableVariables(List<String> variables) {
    if (variables == null || variables.isEmpty()) {
      return null;
    }

    try {
      return objectMapper.writeValueAsString(variables);
    } catch (JsonProcessingException e) {
      log.error("Failed to serialize available variables: {}", variables, e);
      return null;
    }
  }
}
