package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.domain.v1.admin.dto.BroadcastNotificationRequest;
import com.easyrent.backend.domain.v1.admin.dto.MarketingSmsRequest;
import com.easyrent.backend.domain.v1.admin.dto.MarketingSmsResponse;
import com.easyrent.backend.domain.v1.admin.entity.AdminLog;
import com.easyrent.backend.domain.v1.admin.service.AdminLogService;
import com.easyrent.backend.domain.v1.admin.service.AdminMarketingSmsService;
import com.easyrent.backend.domain.v1.admin.service.AdminNotificationService;
import com.easyrent.backend.domain.v1.notification.alimtalk.AlimTalkService;
import com.easyrent.backend.domain.v1.notification.alimtalk.AlimTalkType;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import com.easyrent.backend.global.common.MessageResponse;
import com.easyrent.backend.global.exception.CustomException;
import com.easyrent.backend.global.exception.ErrorCode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** 관리자 알림 API */
@RestController
@RequestMapping("/api/v1/admin/notifications")
@RequiredArgsConstructor
@Tag(name = "Admin Notification", description = "관리자 알림 API")
public class AdminNotificationController {

  private final AdminNotificationService adminNotificationService;
  private final AdminMarketingSmsService adminMarketingSmsService;
  private final UserRepository userRepository;
  private final AlimTalkService alimTalkService;
  private final AdminLogService adminLogService;

  @PostMapping("/alimtalk-test/{memberCode}")
  @PreAuthorize("hasRole('ADMIN')")
  @Operation(
      summary = "리마인드 알림톡 시험 발송",
      description = "리마인드 알림톡 A1(D-3)·A2(D-1)·A3(당일 미결제)·A4(당일 송금 예정)를 해당 회원 휴대폰으로 한 번씩 보냅니다.")
  public ResponseEntity<Map<String, Object>> sendAlimTalkTest(@PathVariable String memberCode) {
    User user =
        userRepository
            .findByMemberCode(memberCode)
            .orElseThrow(() -> new CustomException(ErrorCode.USER_NOT_FOUND));
    List<AlimTalkType> sent = alimTalkService.sendReminderSamples(user);
    adminLogService.log(
        AdminLog.ActionType.ALIMTALK_TEST_SEND,
        "USER",
        user.getId(),
        "리마인드 알림톡 시험 발송: " + memberCode,
        Map.of("memberCode", memberCode, "types", sent.toString()));
    return ResponseEntity.ok(Map.of("memberCode", memberCode, "types", sent));
  }

  /**
   * 알림 일괄 전송
   *
   * @param request 알림 전송 요청
   * @return 성공 메시지
   */
  @PostMapping("/broadcast")
  @PreAuthorize("hasRole('ADMIN')")
  @Operation(summary = "알림 일괄 전송", description = "전체 또는 특정 사용자에게 알림을 일괄 전송합니다")
  public ResponseEntity<MessageResponse> broadcastNotification(
      @Valid @RequestBody BroadcastNotificationRequest request) {

    adminNotificationService.broadcastNotification(request);

    return ResponseEntity.ok(MessageResponse.builder().message("알림이 성공적으로 전송되었습니다").build());
  }

  /**
   * 광고 문자(LMS) 일괄 발송. 광고성 수신 동의자에게만 보내며, "(광고)" 표기와 무료 수신거부 번호는 서버가 붙인다.
   *
   * @param request 발송 요청
   * @return 발송 요청 대상 수
   */
  @PostMapping("/marketing-sms/preview")
  @PreAuthorize("hasRole('ADMIN')")
  @Operation(
      summary = "광고 문자 발송 미리보기",
      description = "실제 발송 없이 대상 수와 (광고)·수신거부 문구가 붙은 최종 본문을 돌려줍니다.")
  public ResponseEntity<MarketingSmsResponse> previewMarketingSms(
      @Valid @RequestBody MarketingSmsRequest request) {
    return ResponseEntity.ok(adminMarketingSmsService.preview(request));
  }

  @PostMapping("/marketing-sms")
  @PreAuthorize("hasRole('ADMIN')")
  @Operation(
      summary = "광고 문자 발송",
      description = "광고성 수신 동의자에게 LMS 를 비동기로 발송합니다. 21시~익일 8시에는 거부됩니다.")
  public ResponseEntity<MarketingSmsResponse> sendMarketingSms(
      @Valid @RequestBody MarketingSmsRequest request) {
    return ResponseEntity.ok(adminMarketingSmsService.send(request));
  }
}
