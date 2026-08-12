package com.easyrent.backend.domain.v1.user.service;

import com.easyrent.backend.domain.v1.notification.entity.Notification.NotificationType;
import com.easyrent.backend.domain.v1.notification.service.NotificationService;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.easyrent.backend.domain.v1.user.entity.UserStatus;
import com.easyrent.backend.domain.v1.user.repository.UserRepository;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 정보통신망법 휴면계정 처리 서비스.
 *
 * <ul>
 *   <li>1년(365일) 미접속 → status=DORMANT 전환, deleted boolean 은 유지
 *   <li>30일 전(335일 미접속) → 휴면 예정 안내 푸시/인앱 알림 1회
 * </ul>
 *
 * <p>안내 채널은 일단 인앱+푸시. 추후 SMS/이메일 발송 인프라가 추가되면 확장.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DormancyService {

  private static final int DORMANCY_DAYS = 365;
  private static final int NOTICE_DAYS = 335; // 30일 전 통지

  private final UserRepository userRepository;
  private final NotificationService notificationService;

  /** 휴면 예정 안내 발송. 멱등: 마지막 접속 이후 한 번만 발송. */
  @Transactional
  public int sendDormancyNotices() {
    LocalDateTime noticeThreshold = LocalDateTime.now().minusDays(NOTICE_DAYS);
    List<User> targets = userRepository.findDormancyNoticeCandidates(noticeThreshold);
    LocalDateTime now = LocalDateTime.now();
    int sent = 0;
    for (User u : targets) {
      try {
        notificationService.createAndSendNotification(
            u,
            NotificationType.DORMANCY,
            "30일 뒤 휴면 계정으로 전환돼요",
            "최근 활동이 없어 30일 뒤 휴면 상태로 분리 보관돼요. 계속 이용하시려면 한 번만 접속해주세요.",
            u.getId(),
            "USER");
        u.setDormancyNoticeSentAt(now);
        sent++;
      } catch (Exception e) {
        log.warn("[Dormancy] 안내 발송 실패 userId={}: {}", u.getId(), e.getMessage());
      }
    }
    log.info("[Dormancy] 휴면 예정 안내 발송 {}건", sent);
    return sent;
  }

  /** 휴면 전환: 365일 미접속 활성 사용자를 DORMANT 로. */
  @Transactional
  public int convertToDormant() {
    LocalDateTime dormancyThreshold = LocalDateTime.now().minusDays(DORMANCY_DAYS);
    List<User> targets = userRepository.findDormancyCandidates(dormancyThreshold);
    int converted = 0;
    for (User u : targets) {
      u.setStatus(UserStatus.DORMANT);
      // 휴면 전환 안내도 같이
      try {
        notificationService.createAndSendNotification(
            u,
            NotificationType.DORMANCY,
            "휴면 계정으로 전환됐어요",
            "오랜만에 보네요. 다시 이용하시려면 휴대폰 인증으로 휴면을 해제해주세요.",
            u.getId(),
            "USER");
      } catch (Exception e) {
        log.warn("[Dormancy] 전환 안내 발송 실패 userId={}: {}", u.getId(), e.getMessage());
      }
      converted++;
    }
    log.info("[Dormancy] 휴면 전환 {}건", converted);
    return converted;
  }
}
