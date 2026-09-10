package com.easyrent.backend.domain.v1.admin.service;

import com.easyrent.backend.domain.v1.admin.dto.AdminIconResponse;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** 혜택 카드용 아이콘 목록 제공 - easyrent.example.com/ad/ 기반 */
@Service
public class AdminIconService {

  private static final List<IconDef> ICONS =
      List.of(
          new IconDef("calendar-icon.svg", "캘린더"),
          new IconDef("clock-icon.svg", "시계"),
          new IconDef("firework-icon.svg", "불꽃놀이"),
          new IconDef("heart-icon.svg", "하트"),
          new IconDef("percent-icon.svg", "퍼센트"),
          new IconDef("send-icon.svg", "전송"),
          new IconDef("ticket-icon.svg", "티켓"));

  @Value("${easyrent.icon-base-url:https://easyrent.example.com/ad}")
  private String iconBaseUrl;

  /** 관리자 혜택 등록 시 선택 가능한 아이콘 목록 */
  public List<AdminIconResponse> getIcons() {
    String base = iconBaseUrl.endsWith("/") ? iconBaseUrl : iconBaseUrl + "/";
    return ICONS.stream()
        .map(
            icon ->
                AdminIconResponse.builder()
                    .name(icon.filename)
                    .url(base + icon.filename)
                    .label(icon.label)
                    .build())
        .toList();
  }

  private record IconDef(String filename, String label) {}
}
