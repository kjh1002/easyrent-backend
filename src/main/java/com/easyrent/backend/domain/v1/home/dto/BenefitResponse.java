package com.easyrent.backend.domain.v1.home.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "홈 혜택 응답")
public record BenefitResponse(
    @Schema(description = "혜택 ID", example = "1") Long id,
    @Schema(description = "아이콘 URL", example = "https://easyrent.example.com/ad/heart-icon.svg")
        String iconUrl,
    @Schema(description = "혜택 제목", example = "월세 수수료") String title,
    @Schema(description = "혜택 설명", example = "최대 50,000원 상당") String description) {}
