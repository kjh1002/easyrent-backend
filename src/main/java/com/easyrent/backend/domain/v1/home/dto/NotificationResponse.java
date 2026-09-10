package com.easyrent.backend.domain.v1.home.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "홈 공지 응답")
public record NotificationResponse(
    @Schema(description = "공지 ID", example = "1") Long id,
    @Schema(description = "아이콘 URL", example = "https://easyrent.example.com/ad/bell-icon.svg")
        String iconUrl,
    @Schema(description = "라벨 (카테고리)", example = "이벤트") String label,
    @Schema(description = "공지 제목", example = "위대한! 동의가 나 에일으로 입금") String title,
    @Schema(description = "공지 설명", example = "지금 바로 시작해보세요") String description) {}
