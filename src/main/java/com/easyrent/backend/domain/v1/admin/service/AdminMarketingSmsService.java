package com.easyrent.backend.domain.v1.admin.service;

import com.easyrent.backend.domain.v1.admin.dto.MarketingSmsRequest;
import com.easyrent.backend.domain.v1.admin.dto.MarketingSmsResponse;
import com.easyrent.backend.domain.v1.admin.entity.AdminLog;
import com.easyrent.backend.domain.v1.notification.sms.MarketingSmsSender;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 관리자 광고 문자 발송. 서비스 내 광고성 수신 동의(notificationMarketing)를 끈 사용자에게는 보내지 않는다.
 *
 * <p>정보통신망법 제50조 제3항 — 21시~익일 8시에는 별도 동의 없이 광고를 보낼 수 없어 요청 자체를 거부한다.
 */
@Service
@RequiredArgsConstructor
public class AdminMarketingSmsService {

  private static final ZoneId KST = ZoneId.of("Asia/Seoul");

  private final UserRepository userRepository;
  private final MarketingSmsSender marketingSmsSender;
  private final AdminLogService adminLogService;

  public MarketingSmsResponse preview(MarketingSmsRequest request) {
    if (!marketingSmsSender.isConfigured()) {
      throw new CustomException(ErrorCode.MARKETING_SMS_NOT_CONFIGURED);
    }
    return new MarketingSmsResponse(
        targetPhones(request).size(), marketingSmsSender.buildText(request.getMessage()));
  }

  public MarketingSmsResponse send(MarketingSmsRequest request) {
    if (isQuietHours(LocalTime.now(KST))) {
      throw new CustomException(ErrorCode.MARKETING_SMS_QUIET_HOURS);
    }
    if (!marketingSmsSender.isConfigured()) {
      throw new CustomException(ErrorCode.MARKETING_SMS_NOT_CONFIGURED);
    }

    List<String> phones = targetPhones(request);
    String text = marketingSmsSender.buildText(request.getMessage());

    // 광고 전송 이력 — 언제 무엇을 몇 명에게 보냈는지 (수신번호는 남기지 않음).
    adminLogService.log(
        AdminLog.ActionType.MARKETING_SMS_SEND,
        "MARKETING_SMS",
        null,
        "광고 문자 발송: " + request.getSubject() + " (" + phones.size() + "명)",
        Map.of("subject", request.getSubject(), "text", text, "targetCount", phones.size()));

    if (!phones.isEmpty()) {
      marketingSmsSender.sendAll(phones, request.getSubject(), text);
    }
    return new MarketingSmsResponse(phones.size(), text);
  }

  private List<String> targetPhones(MarketingSmsRequest request) {
    List<String> codes = request.getTargetMemberCodes();
    boolean hasCodes = codes != null && !codes.isEmpty();
    if (request.isSendToAll() == hasCodes) {
      throw new CustomException(ErrorCode.INVALID_INPUT);
    }
    return request.isSendToAll()
        ? userRepository.findMarketingSmsPhones()
        : userRepository.findMarketingSmsPhonesByMemberCodeIn(codes);
  }

  static boolean isQuietHours(LocalTime t) {
    return !t.isBefore(LocalTime.of(21, 0)) || t.isBefore(LocalTime.of(8, 0));
  }
}
