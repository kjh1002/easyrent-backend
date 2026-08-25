package com.easyrent.backend.domain.v1.admin.dto;

import com.easyrent.backend.domain.v1.contract.entity.Contract;
import com.easyrent.backend.domain.v1.payment.entity.Payment;
import com.easyrent.backend.domain.v1.user.entity.User;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.Duration;
import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Getter;

/**
 * 어드민 SPA(figma.site) Header 의 Notification 인터페이스와 1:1 매핑.
 *
 * <pre>{ id, type:'contract'|'transaction'|'member'|'system', title, description,
 *   time, read, navigateTo }</pre>
 *
 * <p>figma 가 mock 배열로 들고 있던 알림을 실데이터로 대체. 운영 알림은 별도 저장소 없이 최근 도메인 이벤트(계약 검수대기 / 결제 실패 / 신규 가입)에서
 * 파생한다.
 *
 * <ul>
 *   <li>{@code time} 은 서버 기준 상대 시각 문자열("5분 전" 등) — figma 가 그대로 렌더.
 *   <li>{@code read} 는 읽음 저장소가 없어 발생 24시간 이내면 미읽음으로 간주(배지 카운트용). 클릭/모두읽음은 프론트 메모리에서 처리.
 *   <li>{@code occurredAt} 은 병합 정렬용이며 직렬화에서 제외.
 * </ul>
 */
@Getter
@Builder
public class AdminConsoleNotificationResponse {

  private static final long UNREAD_WINDOW_HOURS = 24;

  /** 여러 소스 병합 후 최신순 정렬용. JSON 직렬화 제외. */
  @JsonIgnore private LocalDateTime occurredAt;

  private String id;
  private String type; // contract | transaction | member | system
  private String title;
  private String description;
  private String time; // "방금 전" | "N분 전" | "N시간 전" | "N일 전" | "yyyy-MM-dd"
  private boolean read;
  private String navigateTo; // contracts | transactions | members | dashboard

  /** 계약 검수 대기 → "새 계약서 제출". */
  public static AdminConsoleNotificationResponse contract(Contract c, LocalDateTime now) {
    LocalDateTime at = c.getCreatedAt();
    return AdminConsoleNotificationResponse.builder()
        .occurredAt(at)
        .id("contract-" + c.getId())
        .type("contract")
        .title("새 계약서 제출")
        .description(userLabel(c.getUser()) + "님이 임대차계약서를 제출했습니다.")
        .time(relativeTime(at, now))
        .read(isRead(at, now))
        .navigateTo("contracts")
        .build();
  }

  /** 결제 실패 → "결제 실패 발생". */
  public static AdminConsoleNotificationResponse payment(Payment p, LocalDateTime now) {
    LocalDateTime at = p.getCreatedAt();
    return AdminConsoleNotificationResponse.builder()
        .occurredAt(at)
        .id("transaction-" + p.getId())
        .type("transaction")
        .title("결제 실패 발생")
        .description(userLabel(p.getUser()) + "님의 월세 결제가 실패했습니다.")
        .time(relativeTime(at, now))
        .read(isRead(at, now))
        .navigateTo("transactions")
        .build();
  }

  /** 신규 가입 → "신규 회원 가입". */
  public static AdminConsoleNotificationResponse member(User u, LocalDateTime now) {
    LocalDateTime at = u.getCreatedAt();
    String name = u.getName() != null ? u.getName() : "신규 회원";
    return AdminConsoleNotificationResponse.builder()
        .occurredAt(at)
        .id("member-" + u.getId())
        .type("member")
        .title("신규 회원 가입")
        .description(name + "님이 " + providerLabel(u.getProvider()) + "로 가입했습니다.")
        .time(relativeTime(at, now))
        .read(isRead(at, now))
        .navigateTo("members")
        .build();
  }

  /** "{이름}({memberCode})" — 코드 없으면 이름만, 둘 다 없으면 "회원". */
  private static String userLabel(User u) {
    if (u == null) return "회원";
    String name = u.getName() != null ? u.getName() : "회원";
    String code = u.getMemberCode();
    return (code != null && !code.isBlank()) ? name + "(" + code + ")" : name;
  }

  private static String providerLabel(String provider) {
    if (provider == null) return "이메일";
    switch (provider.toUpperCase()) {
      case "KAKAO":
        return "카카오";
      case "NAVER":
        return "네이버";
      case "GOOGLE":
        return "구글";
      case "APPLE":
        return "애플";
      case "EMAIL":
        return "이메일";
      default:
        return provider;
    }
  }

  private static boolean isRead(LocalDateTime at, LocalDateTime now) {
    if (at == null) return true;
    return at.isBefore(now.minusHours(UNREAD_WINDOW_HOURS));
  }

  private static String relativeTime(LocalDateTime at, LocalDateTime now) {
    if (at == null) return "";
    Duration d = Duration.between(at, now);
    if (d.isNegative()) return "방금 전";
    long mins = d.toMinutes();
    if (mins < 1) return "방금 전";
    if (mins < 60) return mins + "분 전";
    long hours = d.toHours();
    if (hours < 24) return hours + "시간 전";
    long days = d.toDays();
    if (days < 7) return days + "일 전";
    return at.toLocalDate().toString();
  }
}
