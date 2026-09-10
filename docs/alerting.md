# 슬랙 장애 알림

목적은 하나다 — **장애를 즉시 인지한다.** 대시보드를 들여다보고 있어야만 알 수 있는 정보는 알림이 아니다.
로그(`docs/logging.md`)와 메트릭(`docs/observability.md`)이 "무슨 일이 있었는지 파고드는" 도구라면, 이 문서의 알림은 "지금 봐야 하는가"만 알린다.

## 1. 구성

| 클래스 | 역할 |
|---|---|
| `global/alert/SlackNotifier.java` | 웹훅 발송기. 비동기·타임아웃 5초·재시도 1회. 웹훅이 비어 있으면 전체 비활성 |
| `global/alert/AlertThrottle.java` | 중복 억제. 키별 첫 발생 즉시 발송 + 창 종료 시 요약 1건 |
| `global/alert/AlertLevel.java` | 레벨별 이모지/색 |
| `global/alert/AlertSanitizer.java` | PII·비밀값 제거, IP 마스킹, 길이 절단 |
| `global/alert/SlackAlertAppender.java` | logback appender — ERROR 로그를 알림으로 전환(prod 전용) |
| `global/alert/DiskUsageMonitor.java` | 로그 파티션 사용률 감시(매시간 검사, 1일 1회 알림) |
| `domain/v1/admin/controller/AdminAlertController.java` | 연동 점검용 관리자 API |

## 2. 알림 종류 (10종)

| 종류 | 레벨 | 트리거 위치 | 억제 키 |
|---|---|---|---|
| 애플리케이션 에러 | 🔴 CRITICAL | `SlackAlertAppender` (root logger 의 ERROR) | `error:{예외클래스}@{로거}` |
| 5xx 응답 | 🟠 WARN | `RequestLoggingFilter` — `status >= 500` | `http5xx:{경로}:{상태}` |
| 비정상 종료 감지 | 🟣 LIFECYCLE | `ApplicationLifecycleLogger` 기동 시 | `unclean-shutdown:{노드}` |
| 앱 기동 완료 | 🔵 INFO | `ApplicationLifecycleLogger` — `ApplicationReadyEvent` | `startup:{노드}` |
| 관리자 로그인 실패 급증 | 🟡 SECURITY | `AdminAuthService` — 실패 5회 잠금 시 | `admin-lockout:{관리자명}` |
| DB/Redis 연결 실패 | 🔴 CRITICAL | `SlackAlertAppender` — 예외 체인에서 패턴 검출 | `conn:{redis\|db}` |
| 디스크 85% 초과 | 🟠 WARN | `DiskUsageMonitor` — 매시 3분 검사 | `disk:{노드}` (창 24시간) |
| 외부 서비스 실패 | ⚫ EXTERNAL | `GeminiOcrService` / `DanalPaymentClient` / `AlimTalkSender` | `external:{서비스}:{단계}` |
| 결제 실패 | 🔴 CRITICAL | `PaymentService.handleSuccess` — PG 승인 예외 | `payment-fail:{사유코드}` |
| 로그 업로드 실패 | 🟠 WARN | `LogArchiveScheduler.upload` 예외 | `log-upload:{버킷}` |

### DB/Redis 연결 실패 판별

ERROR 이벤트의 **로그 메시지 + 예외 체인(최대 10단계)** 에서 다음 문자열을 찾는다.

- `RedisConnectionException`, `RedisConnectionFailureException` → 대상 `redis`
- `CannotGetJdbcConnection`, `Communications link` → 대상 `db`

일치하면 "애플리케이션 에러" 대신 "DB/Redis 연결 실패"로 승격되고, 억제 키가 대상별로 묶여 커넥션풀이 뿜는 수백 건이 1건이 된다.

### 비정상 종료 판정

`${log.dir}` 아래 표식 파일 2개로 판정한다(로그 볼륨은 컨테이너 재생성에도 살아남는다).

- `.clean-shutdown-{노드}` — `ContextClosedEvent` 에서 기록. 다음 기동 때 있으면 **계획된 재기동**으로 보고 지운다.
- `.last-boot-{노드}` — 매 기동 시 기록.

`.clean-shutdown` 이 없는데 `.last-boot` 이 있으면 → 직전 프로세스가 종료 훅도 못 남기고 사라진 것(OOM kill, SIGKILL, 호스트 다운) → 알림.
둘 다 없으면 **그 노드의 최초 기동**이므로 알리지 않는다(오탐 방지).

## 3. 중복 억제 정책

```
1회차 발생  → 즉시 발송, 억제 창(기본 5분) 오픈
2..N회차   → 발송 없음, 카운트만 누적
창 종료     → 누적분이 1건 이상이면 "지난 5분간 N회 더 발생" 요약 1건
그 다음 발생 → 다시 "첫 발생"으로 즉시 발송
```

- 요약 발송은 `SlackNotifier.flushSuppressedSummaries()` 가 30초마다 만료된 창을 훑어 처리한다.
- 상태는 **노드 로컬(인메모리)** 이다. be1/be2 가 각자 세므로 같은 장애에 노드당 1건, 최대 2건이 올 수 있다.
  의도된 트레이드오프다 — Redis 공유 카운터를 쓰면 Redis 장애 시 알림 자체가 죽고, "어느 노드가 아픈지"도 사라진다.
- 재기동하면 억제 상태는 초기화된다(=진행 중인 장애가 재기동 직후 1건 더 나온다). 이는 오히려 바람직하다.
- 키 개수 상한 1,000. 초과 시 만료된 창부터 정리한다.

## 4. 개인정보 보호

알림 채널은 로그 파일보다 접근 통제가 약하다(모바일 알림·검색·외부 공유). 그래서 **알림에는 식별자만 넣는다.**

- **금지**: 전화번호, 계좌번호, 이름, 이메일, 카드번호, 토큰, 비밀번호
- **결제 알림에 금액·카드정보를 넣지 않는다.** 결제ID·계약ID·사유코드만 싣는다.
- **알림톡 실패 알림에 수신번호를 (마스킹본조차) 넣지 않는다.** 템플릿 유형과 예외 종류만.
- `clientIp` 는 항상 마스킹: `121.178.12.34` → `121.178.*.*` (IPv6 는 앞 2블록)

`AlertSanitizer` 의 두 경로:

| 메서드 | 용도 | 처리 |
|---|---|---|
| `text(v, max)` | 예외 메시지·응답 본문 등 **내용을 통제할 수 없는 문자열** | 비밀값 제거 + 이메일 마스킹 + **연속 숫자 10자리 이상 마스킹** + 200자(기본) 절단 |
| `identifier(v, max)` | 컨텍스트 블록의 **식별자**(결제ID·계약ID·traceId) | 비밀값 제거 + 이메일 마스킹 + 절단 (숫자 보존) |

`identifier()` 가 숫자를 보존하는 이유는 결제ID가 마스킹되면 알림이 무용지물이기 때문이다.
대신 **이 경로에는 호출자가 PII 를 넣지 않을 책임이 있다** — `SecurityAuditLogger` 와 같은 규약이다.

예외 스택은 **앞 3줄만** 넣는다. 전체 스택은 로그 파일(`easyrent.jsonl`)에 온전히 남는다.

## 5. 무한루프 방지 (3중)

알림 실패 → 에러 로그 → 그 로그가 다시 알림 → … 의 고리를 세 겹으로 끊는다.

1. **로거 이름 제외** — `SlackAlertAppender` 는 로거 이름이 `com.easyrent.backend.global.alert` 로 시작하는 이벤트를 무조건 버린다.
   `logback-spring.xml` 에서도 이 패키지를 `additivity="false"` 로 분리해 root(=SLACK appender)에 올라가지 않게 한다.
2. **발송 스레드 플래그** — `SlackNotifier.isDispatching()` (ThreadLocal). 발송 경로에서 라이브러리가 무엇을 로깅하든 재진입하지 않는다.
   appender 와 `SlackNotifier.send()` 양쪽에서 검사한다.
3. **억제** — 루프가 생기더라도 시그니처별로 창당 1건이라 발송량이 폭주하지 않는다.

## 6. 요청 처리 영향 차단

- 모든 발송은 전용 스레드풀(`slack-alert-*`, core 1 / max 2, 데몬)에서 처리한다.
- 큐 상한 500, 초과 시 **`DiscardPolicy` 로 버린다.** `CallerRunsPolicy` 를 쓰지 않는 것이 핵심이다 —
  알림이 밀린다고 결제/로그인 응답이 느려지면 본말전도다. 알림은 유실돼도 되지만 서비스는 느려지면 안 된다.
- HTTP 타임아웃 5초(연결·응답), 실패 시 재시도 1회. 두 번 다 실패하면 포기하고 WARN 로그만 남긴다.
- 모든 트리거 지점의 알림 호출은 `try/catch(Exception)` 로 감싸 예외를 삼킨다. 알림이 기존 흐름을 바꾸지 않는다.

## 7. 설정

`application.properties`:

```properties
alert.slack.webhook-url=${SLACK_WEBHOOK_URL:}
alert.slack.enabled=${ALERT_SLACK_ENABLED:true}
alert.throttle-seconds=${ALERT_THROTTLE_SECONDS:300}
alert.disk.threshold-percent=${ALERT_DISK_THRESHOLD:85}
alert.disk.cron=${ALERT_DISK_CRON:0 3 * * * *}
```

| 환경변수 | 기본값 | 설명 |
|---|---|---|
| `SLACK_WEBHOOK_URL` | (빈 값) | 인커밍 웹훅 URL. **비어 있으면 알림 기능 전체 비활성** |
| `ALERT_SLACK_ENABLED` | `true` | 킬 스위치. 웹훅이 있어도 `false` 면 발송 안 함 |
| `ALERT_THROTTLE_SECONDS` | `300` | 억제 창(초) |
| `ALERT_DISK_THRESHOLD` | `85` | 디스크 경고 임계(%) |
| `ALERT_DISK_CRON` | `0 3 * * * *` | 디스크 검사 주기 |

CI(`.github/workflows/deploy.yml`)가 `.env` 로 주입한다. `SLACK_WEBHOOK_URL` 은 GitHub Secret,
나머지는 GitHub Variables 에서 덮어쓸 수 있다.

노드 식별은 기존 `LOG_NODE_NAME`(be1/be2)을 재사용한다. 없으면 호스트명.

### 프로파일

ERROR 로그 → 알림 연결(`SLACK` appender)은 **prod 프로파일에서만** 활성이다.
그 외 알림(5xx, 결제, 외부연동 등)은 코드 경로에서 호출되므로 프로파일과 무관하지만,
**웹훅이 비어 있으면 어차피 전부 no-op** 이라 로컬/개발에서 오발송이 일어나지 않는다.

## 8. 끄는 방법

| 범위 | 방법 |
|---|---|
| 전체 중단(즉시) | `.env` 에 `ALERT_SLACK_ENABLED=false` → 컨테이너 재시작 |
| 전체 중단(영구) | GitHub Secret `SLACK_WEBHOOK_URL` 제거 후 재배포 |
| ERROR 로그 알림만 | `logback-spring.xml` prod 블록의 `<appender-ref ref="SLACK"/>` 제거 |
| 소음 완화 | `ALERT_THROTTLE_SECONDS` 를 늘린다(예: `900` = 15분) |
| 디스크 알림만 | `ALERT_DISK_THRESHOLD=101` (도달 불가 임계) |

한 노드만 끄려면 해당 노드의 `~/easyrent-spring/.env` 를 고치고 `docker compose up -d` 한다.

## 9. 배포 후 점검

관리자 인증 상태에서:

```bash
curl -X POST https://<도메인>/api/v1/admin/alerts/test \
  -H "Authorization: Bearer <ADMIN_ACCESS_TOKEN>"
# → {"sent":true}
```

- 억제를 건너뛰므로 연속 호출해도 매번 발송된다.
- `sent:false` 면 웹훅 미설정이거나 `ALERT_SLACK_ENABLED=false` 다.
- 누가 호출했는지는 보안 감사 로그(`security.jsonl`)에 `alert_test_sent` 로 남는다.

## 10. 알려진 한계

- **억제 상태가 노드 로컬**이라 2노드 구성에서 같은 장애 알림이 최대 2건 온다(§3).
- **최초 배포 노드에서는 비정상 종료 판정을 하지 않는다** — 표식 파일이 아직 없어 오탐과 구분할 수 없다(§2).
- `${log.dir}` 가 없는 환경(로컬)에서는 비정상 종료 판정을 건너뛴다.
- 알림 큐가 가득 차면(500건) 초과분은 조용히 버려진다. 폭주 상황에서 알림 몇 건보다 서비스 응답이 우선이다.
