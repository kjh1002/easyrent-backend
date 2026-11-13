package com.easyrent.backend.domain.v1.admin.dto;

import jakarta.validation.constraints.Size;

public record AdminTransferRegisterRequest(
    @Size(max = 30, message = "요청자 이름은 30자 이하여야 합니다.") String operator) {}
