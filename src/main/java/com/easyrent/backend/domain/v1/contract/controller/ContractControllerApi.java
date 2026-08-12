package com.easyrent.backend.domain.v1.contract.controller;

import com.easyrent.backend.domain.v1.contract.dto.request.CreateContractRequest;
import com.easyrent.backend.domain.v1.contract.dto.request.UpdateContractRequest;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractCancelResponse;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractFileViewUrlResponse;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractPageResponse;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractResponse;
import com.easyrent.backend.domain.v1.contract.dto.response.ContractUploadUrlResponse;
import com.easyrent.backend.domain.v1.contract.entity.Contract.ContractStatus;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;

@Tag(name = "계약", description = "계약 API")
public interface ContractControllerApi {

  @Operation(summary = "계약 생성", description = "계약 생성 (계약서 업로드 필수)")
  @ApiResponse(responseCode = "201", description = "성공")
  @ApiResponse(responseCode = "400", description = "유효성 검증 실패")
  ResponseEntity<ContractResponse> create(@Valid CreateContractRequest request);

  @Operation(summary = "계약 목록", description = "내 계약 목록 조회")
  @ApiResponse(responseCode = "200", description = "성공")
  ResponseEntity<ContractPageResponse> getContracts(
      @Parameter(
              description =
                  "DRAFT, REGISTERED, REVIEW_PENDING, SCHEDULED, TRANSFERRING, PAID, CANCELLED")
          ContractStatus status,
      @Parameter(description = "페이지 번호 (0부터)") int page,
      @Parameter(description = "페이지 크기") int size);

  @Operation(summary = "계약 상세", description = "계약 상세 조회")
  @ApiResponse(responseCode = "200", description = "성공")
  @ApiResponse(responseCode = "404", description = "계약 없음")
  ResponseEntity<ContractResponse> getContract(@Parameter(description = "계약 ID") Long id);

  @Operation(summary = "계약 수정", description = "자동갱신, 결제일 변경")
  @ApiResponse(responseCode = "200", description = "성공")
  @ApiResponse(responseCode = "400", description = "만료된 계약")
  ResponseEntity<ContractResponse> update(
      @Parameter(description = "계약 ID") Long id, @Valid UpdateContractRequest request);

  @Operation(
      summary = "계약 삭제·결제 취소",
      description =
          "현재 상태에 따라 분기. DRAFT/REGISTERED 는 등록 내역 삭제(상태 유지, soft-delete), "
              + "SCHEDULED 는 결제 취소(status=CANCELLED), 그 외(TRANSFERRING/PAID) 는 거부.")
  @ApiResponse(responseCode = "200", description = "성공")
  @ApiResponse(responseCode = "400", description = "삭제·취소 불가 상태이거나 처리 중인 결제 있음")
  ResponseEntity<ContractCancelResponse> delete(@Parameter(description = "계약 ID") Long id);

  @Operation(
      summary = "계약서 업로드 URL 발급",
      description =
          "OCI Object Storage Presigned URL(PAR) 발급. "
              + "uploadUrl로 PUT 요청 후 fileUrl을 계약 생성 시 contractFileUrl로 사용")
  @ApiResponse(responseCode = "200", description = "성공")
  @ApiResponse(responseCode = "400", description = "잘못된 파일 확장자")
  ResponseEntity<ContractUploadUrlResponse> createUploadUrl(
      @Parameter(description = "파일명 (확장자 검증용, 선택)") String fileName);

  @Operation(
      summary = "계약서/연장서/사업자등록증 이미지 조회 URL 발급",
      description =
          "버킷 비공개 시 브라우저/앱에서 이미지 조회용 임시 URL. "
              + "viewUrl로 GET 요청 시 이미지 표시 (1시간 유효). type: lease(기본), extension, business")
  @ApiResponse(responseCode = "200", description = "성공")
  @ApiResponse(responseCode = "404", description = "계약/파일 없음")
  ResponseEntity<ContractFileViewUrlResponse> getContractFileViewUrl(
      @Parameter(description = "계약 ID") Long id,
      @Parameter(description = "파일 유형: lease, extension, business") String type);
}
