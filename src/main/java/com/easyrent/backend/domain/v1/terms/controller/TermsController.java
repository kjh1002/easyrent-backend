package com.easyrent.backend.domain.v1.terms.controller;

import com.easyrent.backend.domain.v1.terms.dto.TermsResponses.TermsDetail;
import com.easyrent.backend.domain.v1.terms.dto.TermsResponses.TermsGroup;
import com.easyrent.backend.domain.v1.terms.service.TermsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 약관/정책 공개 API - 회원가입, 설정 화면 등에서 사용 */
@RestController
@RequestMapping("/api/v1/public/terms")
@RequiredArgsConstructor
@Tag(name = "공개 - 약관", description = "약관/정책 조회 API")
public class TermsController {

  private final TermsService termsService;

  @GetMapping
  @Operation(summary = "약관 목록 조회", description = "카테고리(필수/선택/정책)별 약관 목록 조회")
  public ResponseEntity<List<TermsGroup>> getTerms() {
    List<TermsGroup> response = termsService.getActiveTermsGrouped();
    return ResponseEntity.ok(response);
  }

  @GetMapping("/{code}")
  @Operation(summary = "약관 상세 조회", description = "약관 코드 기준 상세 본문 조회")
  public ResponseEntity<TermsDetail> getTermsDetail(@PathVariable String code) {
    TermsDetail response = termsService.getActiveTermsDetail(code);
    return ResponseEntity.ok(response);
  }
}
