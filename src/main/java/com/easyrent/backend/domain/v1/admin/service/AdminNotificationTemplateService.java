package com.easyrent.backend.domain.v1.admin.service;

import com.easyrent.backend.domain.v1.admin.dto.NotificationTemplateRequest;
import com.easyrent.backend.domain.v1.admin.dto.NotificationTemplateResponse;
import com.easyrent.backend.domain.v1.admin.dto.TemplatePreviewRequest;
import com.easyrent.backend.domain.v1.admin.dto.TemplatePreviewResponse;
import com.easyrent.backend.domain.v1.notification.entity.NotificationTemplate;
import com.easyrent.backend.domain.v1.notification.repository.NotificationTemplateRepository;
import com.easyrent.backend.domain.v1.notification.service.NotificationTemplateService;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 관리자 알림 템플릿 관리 서비스 */
@Service
@RequiredArgsConstructor
@Slf4j
public class AdminNotificationTemplateService {

  private final NotificationTemplateRepository templateRepository;
  private final NotificationTemplateService templateService;
  private final com.easyrent.backend.domain.v1.notification.scheduler.DynamicSchedulerService
      dynamicSchedulerService;

  /**
   * 템플릿 목록 조회 (페이징)
   *
   * @param pageable 페이징 정보
   * @return 템플릿 목록
   */
  @Transactional(readOnly = true)
  public Page<NotificationTemplateResponse> getTemplates(Pageable pageable) {
    return templateRepository.findAll(pageable).map(this::toResponse);
  }

  /**
   * 템플릿 상세 조회
   *
   * @param id 템플릿 ID
   * @return 템플릿 상세
   */
  @Transactional(readOnly = true)
  public NotificationTemplateResponse getTemplate(Long id) {
    NotificationTemplate template =
        templateRepository
            .findById(id)
            .orElseThrow(() -> new CustomException(ErrorCode.TEMPLATE_NOT_FOUND));
    return toResponse(template);
  }

  /**
   * 템플릿 생성
   *
   * @param request 템플릿 생성 요청
   * @return 생성된 템플릿
   */
  @Transactional
  public NotificationTemplateResponse createTemplate(NotificationTemplateRequest request) {
    // 중복 코드 검증
    if (templateRepository.existsByTemplateCode(request.getTemplateCode())) {
      throw new CustomException(ErrorCode.DUPLICATE_TEMPLATE_CODE);
    }

    NotificationTemplate template =
        NotificationTemplate.builder()
            .templateCode(request.getTemplateCode())
            .templateName(request.getTemplateName())
            .notificationType(request.getNotificationType())
            .title(request.getTitle())
            .message(request.getMessage())
            .availableVariables(
                templateService.serializeAvailableVariables(request.getAvailableVariables()))
            .isActive(true)
            .description(request.getDescription())
            .scheduleCron(request.getScheduleCron())
            .build();

    template = templateRepository.save(template);
    log.info("✅ 알림 템플릿 생성: {}", template.getTemplateCode());

    // 스케줄 등록
    dynamicSchedulerService.registerSchedule(template);

    return toResponse(template);
  }

  /**
   * 템플릿 수정
   *
   * @param id 템플릿 ID
   * @param request 템플릿 수정 요청
   * @return 수정된 템플릿
   */
  @Transactional
  public NotificationTemplateResponse updateTemplate(Long id, NotificationTemplateRequest request) {
    NotificationTemplate template =
        templateRepository
            .findById(id)
            .orElseThrow(() -> new CustomException(ErrorCode.TEMPLATE_NOT_FOUND));

    // 템플릿 코드 변경 시 중복 검증
    if (!template.getTemplateCode().equals(request.getTemplateCode())
        && templateRepository.existsByTemplateCode(request.getTemplateCode())) {
      throw new CustomException(ErrorCode.DUPLICATE_TEMPLATE_CODE);
    }

    template.setTemplateCode(request.getTemplateCode());
    template.setTemplateName(request.getTemplateName());
    template.setNotificationType(request.getNotificationType());
    template.setTitle(request.getTitle());
    template.setMessage(request.getMessage());
    template.setAvailableVariables(
        templateService.serializeAvailableVariables(request.getAvailableVariables()));
    template.setDescription(request.getDescription());
    template.setScheduleCron(request.getScheduleCron());

    template = templateRepository.save(template);
    log.info("✅ 알림 템플릿 수정: {}", template.getTemplateCode());

    // 스케줄 재등록
    dynamicSchedulerService.registerSchedule(template);

    return toResponse(template);
  }

  /**
   * 템플릿 삭제
   *
   * @param id 템플릿 ID
   */
  @Transactional
  public void deleteTemplate(Long id) {
    NotificationTemplate template =
        templateRepository
            .findById(id)
            .orElseThrow(() -> new CustomException(ErrorCode.TEMPLATE_NOT_FOUND));

    // 스케줄 취소
    dynamicSchedulerService.cancelSchedule(template.getTemplateCode());

    templateRepository.delete(template);
    log.info("✅ 알림 템플릿 삭제: {}", template.getTemplateCode());
  }

  /**
   * 템플릿 활성화/비활성화
   *
   * @param id 템플릿 ID
   * @return 수정된 템플릿
   */
  @Transactional
  public NotificationTemplateResponse toggleTemplate(Long id) {
    NotificationTemplate template =
        templateRepository
            .findById(id)
            .orElseThrow(() -> new CustomException(ErrorCode.TEMPLATE_NOT_FOUND));

    template.setIsActive(!template.getIsActive());
    template = templateRepository.save(template);

    log.info("✅ 알림 템플릿 {}화: {}", template.getIsActive() ? "활성" : "비활성", template.getTemplateCode());

    // 스케줄 재등록 또는 취소
    if (template.getIsActive()) {
      dynamicSchedulerService.registerSchedule(template);
    } else {
      dynamicSchedulerService.cancelSchedule(template.getTemplateCode());
    }

    return toResponse(template);
  }

  /**
   * 템플릿 미리보기
   *
   * @param request 미리보기 요청
   * @return 미리보기 결과
   */
  public TemplatePreviewResponse previewTemplate(TemplatePreviewRequest request) {
    String preview = templateService.replaceVariables(request.getMessage(), request.getVariables());
    return new TemplatePreviewResponse(preview);
  }

  /**
   * 엔티티 → 응답 DTO 변환
   *
   * @param template 템플릿 엔티티
   * @return 응답 DTO
   */
  private NotificationTemplateResponse toResponse(NotificationTemplate template) {
    return NotificationTemplateResponse.builder()
        .id(template.getId())
        .templateCode(template.getTemplateCode())
        .templateName(template.getTemplateName())
        .notificationType(template.getNotificationType())
        .title(template.getTitle())
        .message(template.getMessage())
        .availableVariables(
            templateService.parseAvailableVariables(template.getAvailableVariables()))
        .isActive(template.getIsActive())
        .description(template.getDescription())
        .scheduleCron(template.getScheduleCron())
        .createdAt(template.getCreatedAt())
        .updatedAt(template.getUpdatedAt())
        .build();
  }
}
