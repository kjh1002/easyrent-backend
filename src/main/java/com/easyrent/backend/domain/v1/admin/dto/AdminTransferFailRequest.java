package com.easyrent.backend.domain.v1.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AdminTransferFailRequest(
    @NotBlank(message = "송금 실패 사유를 입력해주세요.") @Size(max = 200, message = "사유는 200자 이하여야 합니다.")
        String reason) {}
