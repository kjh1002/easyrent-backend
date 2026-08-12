package com.easyrent.backend.domain.v1.admin.dto;

import java.util.Map;
import lombok.Data;

/** 템플릿 미리보기 요청 DTO */
@Data
public class TemplatePreviewRequest {

  private String message;
  private Map<String, String> variables;
}
