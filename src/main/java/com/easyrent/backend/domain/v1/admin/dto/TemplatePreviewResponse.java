package com.easyrent.backend.domain.v1.admin.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/** 템플릿 미리보기 응답 DTO */
@Data
@AllArgsConstructor
public class TemplatePreviewResponse {

  private String preview;
}
