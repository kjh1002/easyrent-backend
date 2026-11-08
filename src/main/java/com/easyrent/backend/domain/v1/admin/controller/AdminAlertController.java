package com.easyrent.backend.domain.v1.admin.controller;

import com.easyrent.backend.global.alert.AlertChannel;
import com.easyrent.backend.global.alert.AlertLevel;
import com.easyrent.backend.global.alert.AlertNotifier;
import com.easyrent.backend.global.logging.SecurityAuditLogger;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 알림 연동 점검용 관리자 API.
 *
 * <p>배포 후 "슬랙 웹훅이 실제로 살아 있는가"를 장애 없이 확인할 수단이 필요해서 둔다. 억제(throttle)를 건너뛰므로 연속 호출해도 매번 발송된다.
 *
 * <p>인증은 관리자 전용({@code /api/v1/admin/**} 은 SecurityConfig 에서 ROLE_ADMIN 필수) + 메서드 보안 이중.
 */
@RestController
@RequestMapping("/api/v1/admin/alerts")
@RequiredArgsConstructor
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "관리자 - 알림", description = "슬랙 알림 연동 점검 API")
@SecurityRequirement(name = "JWT")
public class AdminAlertController {

  private final AlertNotifier alertNotifier;
  private final SecurityAuditLogger securityAuditLogger;

  @PostMapping("/test")
  @Operation(
      summary = "알림 발송 테스트",
      description = "시스템·결제·계약서 검수 채널에 샘플 알림을 1건씩 발송한다. 억제 창을 무시하고 즉시 보낸다.")
  public ResponseEntity<Map<String, Object>> sendTestAlert() {
    String actor = SecurityAuditLogger.currentActor();

    Map<String, String> context = new LinkedHashMap<>();
    context.put("요청자", actor);
    context.put("종류", "연동 점검");

    boolean sent = true;
    for (AlertChannel channel : AlertChannel.values()) {
      sent &=
          alertNotifier.sendNow(
              channel,
              AlertLevel.INFO,
              "알림 연동 테스트 (" + channel.name() + ")",
              "관리자 콘솔에서 발송한 샘플 알림입니다. 이 메시지가 보이면 이 채널의 웹훅 연동은 정상입니다.",
              context);
    }

    // 누가 테스트 알림을 쐈는지도 감사 로그로 남긴다(알림 채널 스팸의 출처 추적).
    securityAuditLogger.event(
        "alert_test_sent",
        actor,
        "ALERT",
        alertNotifier.node(),
        sent ? SecurityAuditLogger.RESULT_SUCCESS : SecurityAuditLogger.RESULT_FAILURE);

    return ResponseEntity.ok(Map.of("sent", sent));
  }
}
