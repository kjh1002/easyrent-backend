package com.easyrent.backend.domain.v1.admin.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record AdminTransferSheetRequest(
    @NotEmpty(message = "결제를 선택해주세요.") @Size(max = 10, message = "한 번에 최대 10건까지 선택할 수 있습니다.")
        List<Long> paymentIds) {}
