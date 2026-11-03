package com.easyrent.backend.domain.v1.admin.dto;

/** 광고 문자 발송 요청 결과. 실제 발송은 비동기라 targetCount 는 발송 요청 대상 수다. */
public record MarketingSmsResponse(int targetCount, String text) {}
