package com.easyrent.backend.domain.v1.contract.controller;

import com.easyrent.backend.domain.v1.contract.dto.request.CreateContractRequest;
import com.easyrent.backend.domain.v1.contract.dto.request.UpdateContractRequest;
import com.easyrent.backend.domain.v1.contract.dto.response.AnalysisJobResponse;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractCancelResponse;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractFileViewUrlResponse;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractPageResponse;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractResponse;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractUploadUrlResponse;
import com.easyrent.backend.domain.v1.contract.entity.AnalysisJob;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import com.easyrent.backend.domain.v1.contract.service.AnalysisJobService;
import com.easyrent.backend.domain.v1.contract.service.AnalysisQueuePublisher;
import com.easyrent.backend.domain.v1.contract.service.ContractService;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import com.easyrent.backend.global.security.UserPrincipal;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/contracts")
@RequiredArgsConstructor
public class ContractController implements ContractControllerApi {

  private final ContractService contractService;
  private final AnalysisJobService analysisJobService;
  private final AnalysisQueuePublisher analysisQueuePublisher;

  private Long getCurrentUserId() {
    return ((UserPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal())
        .getId();
  }

  @Override
  @PostMapping
  public ResponseEntity<ContractResponse> create(
      @RequestBody @Valid CreateContractRequest request) {
    ContractResponse response = contractService.create(getCurrentUserId(), request);
    return ResponseEntity.status(HttpStatus.CREATED).body(response);
  }

  @Override
  @GetMapping
  public ResponseEntity<ContractPageResponse> getContracts(
      @RequestParam(required = false) ContractStatus status,
      @RequestParam(defaultValue = "0") int page,
      @RequestParam(defaultValue = "10") int size) {
    ContractPageResponse response =
        contractService.getContracts(getCurrentUserId(), status, page, size);
    return ResponseEntity.ok(response);
  }

  @Override
  @GetMapping("/{id:\\d+}")
  public ResponseEntity<ContractResponse> getContract(@PathVariable Long id) {
    ContractResponse response = contractService.getContract(getCurrentUserId(), id);
    return ResponseEntity.ok(response);
  }

  @Override
  @PatchMapping("/{id:\\d+}")
  public ResponseEntity<ContractResponse> update(
      @PathVariable Long id, @RequestBody @Valid UpdateContractRequest request) {
    ContractResponse response = contractService.update(getCurrentUserId(), id, request);
    return ResponseEntity.ok(response);
  }

  @Override
  @DeleteMapping("/{id:\\d+}")
  public ResponseEntity<ContractCancelResponse> delete(@PathVariable Long id) {
    ContractCancelResponse response = contractService.delete(getCurrentUserId(), id);
    return ResponseEntity.ok(response);
  }

  @Override
  @PostMapping("/upload-url")
  public ResponseEntity<ContractUploadUrlResponse> createUploadUrl(
      @RequestParam(value = "fileName", required = false) String fileName) {
    ContractUploadUrlResponse response =
        contractService.createUploadUrl(getCurrentUserId(), fileName);
    return ResponseEntity.ok(response);
  }

  @Override
  @GetMapping("/{id:\\d+}/file-url")
  public ResponseEntity<ContractFileViewUrlResponse> getContractFileViewUrl(
      @PathVariable Long id, @RequestParam(value = "type", defaultValue = "lease") String type) {
    ContractFileViewUrlResponse response =
        contractService.getContractFileViewUrl(getCurrentUserId(), id, type);
    return ResponseEntity.ok(response);
  }

  @PostMapping(value = "/analyze-async", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  public ResponseEntity<AnalysisJobResponse> analyzeContractFileAsync(
      @RequestParam("file") MultipartFile file,
      @RequestParam("fileType") String fileType,
      @RequestParam(value = "contractId", required = false) Long contractId) {
    String fileName = file.getOriginalFilename();
    String mimeType = file.getContentType() != null ? file.getContentType() : "image/jpeg";
    byte[] bytes;
    try {
      bytes = file.getBytes();
    } catch (java.io.IOException e) {
      throw new CustomException(ErrorCode.INTERNAL_SERVER_ERROR);
    }

    AnalysisJob job = analysisJobService.create(getCurrentUserId(), fileType, fileName);
    analysisQueuePublisher.enqueue(
        job.jobId(), job.userId(), contractId, fileType, fileName, mimeType, bytes);
    return ResponseEntity.status(HttpStatus.ACCEPTED).body(AnalysisJobResponse.from(job));
  }

  @GetMapping("/analyze-jobs/{jobId}")
  public ResponseEntity<AnalysisJobResponse> getAnalysisJob(@PathVariable String jobId) {
    AnalysisJob job =
        analysisJobService
            .find(jobId)
            .orElseThrow(() -> new CustomException(ErrorCode.RESOURCE_NOT_FOUND));
    if (!job.userId().equals(getCurrentUserId())) {
      throw new CustomException(ErrorCode.FORBIDDEN);
    }
    return ResponseEntity.ok(AnalysisJobResponse.from(job));
  }

  @DeleteMapping("/analyze-jobs/{jobId}")
  public ResponseEntity<Void> cancelAnalysisJob(@PathVariable String jobId) {
    analysisJobService.cancel(jobId, getCurrentUserId());
    return ResponseEntity.noContent().build();
  }
}
