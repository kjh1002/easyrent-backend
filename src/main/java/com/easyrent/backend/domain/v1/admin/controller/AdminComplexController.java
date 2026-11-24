package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.domain.v1.admin.entity.AdminLog;
import com.easyrent.backend.domain.v1.admin.entity.Complex;
import com.easyrent.backend.domain.v1.admin.repository.ComplexRepository;
import com.easyrent.backend.domain.v1.admin.service.AdminLogService;
import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.contract.repository.ContractRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin")
@RequiredArgsConstructor
@PreAuthorize("hasAnyRole('SUPER_ADMIN','OPERATOR')")
@Tag(name = "관리자 - 단지", description = "단지 목록 관리와 계약의 단지 지정")
public class AdminComplexController {

  private final ComplexRepository complexRepository;
  private final ContractRepository contractRepository;
  private final AdminLogService adminLogService;

  @GetMapping("/complexes")
  @Operation(summary = "단지 목록")
  public List<Map<String, Object>> list() {
    return complexRepository.findAll().stream()
        .map(AdminConsoleController::complexSummary)
        .toList();
  }

  @PostMapping("/complexes")
  @Operation(summary = "단지 등록")
  @Transactional
  public Map<String, Object> create(@RequestBody ComplexRequest req) {
    String name = requireName(req);
    if (complexRepository.existsByName(name)) {
      throw new CustomException(ErrorCode.INVALID_INPUT);
    }
    Complex saved = complexRepository.save(new Complex(name, trim(req.getAddress())));
    adminLogService.log(AdminLog.ActionType.COMPLEX_CHANGE, "단지 등록: " + name);
    return AdminConsoleController.complexSummary(saved);
  }

  @PatchMapping("/complexes/{id}")
  @Operation(summary = "단지 이름·주소 수정")
  @Transactional
  public Map<String, Object> update(@PathVariable Long id, @RequestBody ComplexRequest req) {
    String name = requireName(req);
    Complex complex =
        complexRepository
            .findById(id)
            .orElseThrow(() -> new CustomException(ErrorCode.RESOURCE_NOT_FOUND));
    if (!name.equals(complex.getName()) && complexRepository.existsByName(name)) {
      throw new CustomException(ErrorCode.INVALID_INPUT);
    }
    complex.update(name, trim(req.getAddress()));
    adminLogService.log(AdminLog.ActionType.COMPLEX_CHANGE, "단지 수정: " + name);
    return AdminConsoleController.complexSummary(complex);
  }

  @PatchMapping("/contracts/{contractId}/complex")
  @Operation(summary = "계약의 단지 지정 — complexId 가 null 이면 단지 없음(개인)")
  @Transactional
  public Map<String, Object> assign(@PathVariable Long contractId, @RequestBody AssignRequest req) {
    Contract contract =
        contractRepository
            .findByIdAndDeletedFalse(contractId)
            .orElseThrow(() -> new CustomException(ErrorCode.CONTRACT_NOT_FOUND));
    if (req.getComplexId() != null && !complexRepository.existsById(req.getComplexId())) {
      throw new CustomException(ErrorCode.RESOURCE_NOT_FOUND);
    }
    contract.assignComplex(req.getComplexId());
    adminLogService.log(
        AdminLog.ActionType.COMPLEX_CHANGE,
        "계약 "
            + contractId
            + " 단지 지정: "
            + (req.getComplexId() == null ? "없음" : "단지 " + req.getComplexId()));
    Map<String, Object> body = new HashMap<>();
    body.put("contractId", contractId);
    body.put("complexId", req.getComplexId());
    return body;
  }

  private static String requireName(ComplexRequest req) {
    String name = trim(req.getName());
    if (name == null) {
      throw new CustomException(ErrorCode.INVALID_INPUT);
    }
    return name;
  }

  private static String trim(String v) {
    return v == null || v.isBlank() ? null : v.trim();
  }

  @Getter
  public static class ComplexRequest {
    private String name;
    private String address;
  }

  @Getter
  public static class AssignRequest {
    private Long complexId;
  }
}
