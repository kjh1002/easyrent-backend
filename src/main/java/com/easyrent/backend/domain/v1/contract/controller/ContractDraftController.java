package com.easyrent.backend.domain.v1.contract.controller;

import com.easyrent.backend.domain.v1.contract.dto.request.SaveDraftStepRequest;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractDraftResponse;
import com.easyrent.backend.domain.v1.contract.service.ContractDraftService;
import com.easyrent.backend.global.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;

@Tag(name = "계약 Draft", description = "계약 작성 임시저장 API")
@RestController
@RequestMapping("/api/v1/contracts/draft")
@RequiredArgsConstructor
public class ContractDraftController {

  private final ContractDraftService contractDraftService;

  private Long getCurrentUserId() {
    return ((UserPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal())
        .getId();
  }

  @Operation(summary = "작성 중인 Draft 조회", description = "사용자의 작성 중인 계약 Draft를 조회합니다.")
  @GetMapping
  public ResponseEntity<ContractDraftResponse> getDraft() {
    ContractDraftResponse response = contractDraftService.getDraft(getCurrentUserId());
    return ResponseEntity.ok(response);
  }

  @Operation(summary = "새 Draft 생성", description = "새로운 계약 Draft를 생성합니다.")
  @PostMapping
  public ResponseEntity<ContractDraftResponse> createDraft() {
    ContractDraftResponse response = contractDraftService.createDraft(getCurrentUserId());
    return ResponseEntity.status(HttpStatus.CREATED).body(response);
  }

  @Operation(summary = "Draft 단계별 저장", description = "계약 작성 단계별 데이터를 저장합니다.")
  @PatchMapping
  public ResponseEntity<ContractDraftResponse> saveDraftStep(
      @RequestBody SaveDraftStepRequest request) {
    ContractDraftResponse response =
        contractDraftService.saveDraftStep(getCurrentUserId(), request);
    return ResponseEntity.ok(response);
  }

  @Operation(summary = "Draft 삭제", description = "작성 중인 계약 Draft를 삭제합니다.")
  @DeleteMapping
  public ResponseEntity<Void> deleteDraft() {
    contractDraftService.deleteDraft(getCurrentUserId());
    return ResponseEntity.noContent().build();
  }
}
