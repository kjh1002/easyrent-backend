# 로그 영속화 · 운영 로깅 · 오프박스 아카이브

장애 사후 조사와 **증거 보존**이 목적이다. 이전에는 stdout 콘솔 로그만 있어 배포(컨테이너 재생성) 때마다 전부 사라졌고, 실제 장애 조사에서 원인을 규명하지 못했다.

---

## 1. 로그 위치

| 구분 | 컨테이너 경로 | 호스트 경로 |
|---|---|---|
| 애플리케이션 로그(활성) | `/app/logs/easyrent.jsonl` | `~/easyrent-spring/logs/easyrent.jsonl` |
| 애플리케이션 로그(롤링) | `/app/logs/easyrent-YYYY-MM-DD.N.jsonl.gz` | 동일 |
| 보안/감사 로그(활성) | `/app/logs/security.jsonl` | `~/easyrent-spring/logs/security.jsonl` |
| 보안/감사 로그(롤링) | `/app/logs/security-YYYY-MM-DD.N.jsonl.gz` | 동일 |
| 업로드 상태 파일 | `/app/logs/.uploaded` | 동일 |
| 콘솔 로그 | `docker logs spring` | json-file 드라이버 (100MB × 3 로테이션) |

- 파일 로그는 **prod 프로파일에서만** 생성된다(dev/local 은 콘솔만).
- 호스트 볼륨(`./logs:/app/logs`)에 마운트되므로 **컨테이너를 재생성해도 남는다**.
- 파일 appender 는 **동기 + `immediateFlush=true`** 다. 프로세스가 갑자기 죽어도 이미 기록된 줄은 디스크에 남는다.

---

## 2. 형식 (JSON Lines)

한 줄 = 한 JSON 오브젝트. 값은 모두 문자열이다.

| 필드 | 설명 |
|---|---|
| `timestamp` | ISO-8601 (`2026-08-01T04:05:06.789+09:00`), Asia/Seoul |
| `level` | `INFO` / `WARN` / `ERROR` / `DEBUG` |
| `logger` | 로거명 (액세스 로그는 `com.easyrent.backend.access`, 보안 로그는 `SECURITY`) |
| `thread` | 스레드명 |
| `message` | 포맷팅된 메시지 |
| `traceId` | 요청 단위 8자리 추적 ID. 요청 컨텍스트 밖이면 `-` |
| `stackTrace` | 예외가 있을 때만. 20,000자 초과 시 잘림 |
| `clientIp`, `userAgent` | 요청 컨텍스트가 있을 때 자동 부착 |
| (보안 로그) `eventType`, `actor`, `targetType`, `targetId`, `result` | 아래 4절 참고 |

MDC 에 담긴 값은 모두 **JSON 최상위 필드**로 나온다(`jq '.eventType'` 로 바로 조회 가능).

### 요청 로깅 예시 (한 줄)

```json
{"timestamp":"2026-08-01T14:03:11.204+09:00","level":"INFO","logger":"com.easyrent.backend.access","thread":"http-nio-8080-exec-3","message":"method=POST path=/api/v1/payments/prepare status=200 durationMs=142 clientIp=1.2.3.4 userId=1042 userAgent=\"Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X)\" traceId=9f3a1c07","traceId":"9f3a1c07","clientIp":"1.2.3.4","userAgent":"Mozilla/5.0 (iPhone; CPU iPhone OS 17_5 like Mac OS X)"}
```

- `userId` 는 회원이면 숫자 ID, 관리자면 `admin:{username}`, 미인증이면 `-`.
- **5xx 응답이거나 3초 이상 걸린 요청은 `WARN`** 으로 승격된다.
- `/actuator`, 헬스체크, 정적 리소스, Swagger 경로는 제외.
- **쿼리스트링·요청 바디는 절대 기록하지 않는다**(경로만).

---

## 3. 조회 방법

```bash
cd ~/easyrent-spring/logs

# 오늘(활성 파일) 에러만
grep '"level":"ERROR"' easyrent.jsonl | jq .

# 특정 날짜 롤링 파일에서 에러만
zgrep '"level":"ERROR"' easyrent-2026-08-01.*.jsonl.gz | jq .

# 5xx / 느린 요청
grep '"logger":"com.easyrent.backend.access"' easyrent.jsonl | jq -r 'select(.level=="WARN") | .message'

# traceId 로 한 요청 전체 추적 (액세스 로그 + 그 요청이 남긴 모든 애플리케이션 로그가 한 번에 나온다)
zgrep '"traceId":"9f3a1c07"' easyrent-*.jsonl.gz easyrent.jsonl | jq -r '[.timestamp,.level,.logger,.message] | @tsv'

# 특정 결제의 상태 전이 이력
zgrep 'status_transition' easyrent*.jsonl* | jq -r 'select(.message|test("paymentId=8123 ")) | [.timestamp,.message] | @tsv'

# AI 계약 검수 판정 결과
zgrep 'AI_REVIEW' easyrent*.jsonl* | jq -r '.message'
```

### traceId 로 요청 추적하는 흐름

1. 문제가 된 요청을 액세스 로그에서 찾는다 (`path=`, `status=`, 시간대로 필터).
2. 그 줄의 `traceId` 값을 복사한다.
3. `zgrep '"traceId":"<값>"'` 으로 전체 로그를 훑으면 **같은 요청 안에서 실행된 모든 로그**(서비스 로직, 예외 스택, 보안 이벤트)가 시간순으로 나온다.
4. 비동기 워커(`analysis-worker-*`)는 별도 스레드라 traceId 가 붙지 않는다. `jobId` / `contractId` 로 잇는다.

---

## 4. 보안/감사 로그 (`security.jsonl`)

내부자 유출·침해 조사를 위해 애플리케이션 로그와 **분리**해 남긴다. 각 줄에 다음 필드가 반드시 들어간다.

`eventType`, `actor`(관리자명 등), `targetType`, `targetId`, `clientIp`, `userAgent`, `traceId`, `result`

기록되는 이벤트:

| eventType | 시점 |
|---|---|
| `admin_pii_access` | 관리자가 임대인 계좌 등 민감정보를 열람 (`extra`: 대상 키, 열람 필드명) |
| `admin_login_password_ok` / `admin_login_password_failed` | 관리자 1차 로그인 성공/실패 |
| `admin_login_locked` | 로그인 실패 5회 잠금 |
| `admin_otp_failed` / `admin_login_success` | 2FA 검증 실패 / 로그인 완료 |
| `admin_2fa_enabled` / `admin_2fa_disabled` / `admin_2fa_disable_denied` | 2FA 등록·해제 |
| `admin_password_changed` / `admin_password_reset` / `admin_password_change_denied` | 비밀번호 변경 |
| `admin_account_created` / `admin_role_changed` / `admin_account_enabled_changed` | 관리자 계정 생성·권한 변경 |
| `contract_review_approved` / `contract_review_rejected` / `contract_force_cancelled` | 계약 승인·반려·강제해지 |
| `payment_admin_force_cancelled` | 관리자 결제 강제 취소(환불 포함) |
| `application_started` / `application_stopping` | 앱 기동/정상 종료 |

```bash
# 특정 관리자가 언제 무엇을 열람했는지
zgrep '"eventType":"admin_pii_access"' security*.jsonl* | jq -r '[.timestamp,.actor,.targetType,.targetId,.clientIp] | @tsv'

# 관리자 로그인 실패/잠금 추이
zgrep -E '"eventType":"admin_login_(password_failed|locked)"' security*.jsonl* | jq -r '[.timestamp,.actor,.clientIp] | @tsv'
```

### 비정상 종료 판별

`application_started` 다음에 `application_stopping` 없이 다시 `application_started` 가 나오면 **정상 종료 절차를 거치지 않은 종료**(OOM kill, 호스트 다운, 강제 종료)다.

```bash
zgrep -E '"eventType":"application_(started|stopping)"' security*.jsonl* | jq -r '[.timestamp,.eventType,.targetId,.pid] | @tsv'
```

---

## 5. 오프박스 아카이브 (OCI Object Storage)

### 주기

**5분마다**(`log.archive.cron`, 기본 `0 */5 * * * *`). 하루 1회로는 침해 시 공격자가 지우기 전에 올리지 못한다.

### 올라가는 것

1. **롤링 완료 파일**(`.jsonl.gz`) 전부
2. **현재 쓰고 있는 활성 파일**의 gzip 스냅샷 (매 주기 같은 키로 덮어씀 → 버킷 버저닝이 과거본을 보존)

### 객체 키 규칙

```
logs/{node}/{yyyy}/{MM}/easyrent-2026-08-01.0.jsonl.gz      # 애플리케이션 롤링
logs/{node}/{yyyy}/{MM}/2026-08-01-current.jsonl.gz         # 애플리케이션 활성 스냅샷
logs/{node}/security/{yyyy}/{MM}/security-2026-08-01.0.jsonl.gz
logs/{node}/security/{yyyy}/{MM}/2026-08-01-current.jsonl.gz
```

예: `logs/be1/2026/08/easyrent-2026-08-01.0.jsonl.gz`

- `{node}` 는 `LOG_NODE_NAME`(배포 시 `be1`/`be2` 주입), 없으면 호스트명. be1/be2 파일이 서로 덮어쓰지 않게 한다.
- 같은 키는 **덮어쓰기(멱등)** 다.
- 각 객체에 파일의 **SHA-256 체크섬**이 메타데이터 `opc-meta-sha256` 으로 붙는다. 나중에 원본 대조에 쓴다.

```bash
oci os object head -bn <bucket> --name 'logs/be1/2026/08/easyrent-2026-08-01.0.jsonl.gz'   # opc-meta-sha256 확인
sha256sum easyrent-2026-08-01.0.jsonl.gz                                                   # 로컬 값과 대조
```

- 업로드 이력은 `${LOG_DIR}/.uploaded` 에 `파일명=바이트수` 로 기록해 중복 업로드를 막는다. 파일이 커지면 다시 올린다.
- **업로드 후 로컬 파일은 지우지 않는다.** 로컬 보존은 logback `maxHistory` 담당.
- 업로드 실패는 ERROR 로그만 남기고 앱에 영향을 주지 않으며, 다음 주기에 재시도한다.
- 버킷: `LOG_ARCHIVE_BUCKET` 이 비어있지 않으면 그 값, 아니면 `OCI_BUCKET_NAME`.

---

## 6. 보존 정책

| 대상 | 보존 |
|---|---|
| 로컬 파일 | 90일 (`LOG_MAX_HISTORY`), 총량 상한 10GB (`LOG_TOTAL_SIZE_CAP`), 파일당 20MB 롤링 (`LOG_MAX_FILE_SIZE`) |
| OCI 오브젝트 | **삭제 정책 없음 (영구)**. 라이프사이클 규칙을 걸지 않는다 |
| docker json-file (콘솔) | 100MB × 3 |

---

## 7. 증거 보존 관점 — 위협별 대응

| 위협 | 무엇이 대응하나 |
|---|---|
| **서버가 갑자기 다운** (OOM/호스트 장애) | 동기 + `immediateFlush=true` → 마지막 순간까지 디스크에 기록. 호스트 볼륨이라 컨테이너 재생성에도 생존. `application_started`/`application_stopping` 쌍으로 비정상 종료 판별. 5분 주기 오프박스 업로드로 **인스턴스가 통째로 사라져도** 최대 5분치만 손실 |
| **외부 침해** (서버 장악 후 로그 삭제) | 5분마다 오프박스 업로드 → 지우기 전에 이미 버킷에 존재. 버킷 버저닝 + Retention Rule 을 켜면 삭제·변조 불가(§8). SHA-256 메타데이터로 사후 변조 대조 |
| **내부자(관리자)의 고의 정보 유출** | `security.jsonl` 분리 기록: 누가(`actor`) 언제 어떤 대상(`targetType`/`targetId`)의 PII 를 열람했는지 + IP/UA/traceId. DB `admin_log` 테이블이 지워져도 파일·버킷에 남는다. 액세스 로그로 열람 API 호출 패턴(대량 조회 등)까지 재구성 가능 |
| **로그 자체의 변조** | 코드에 로그 파일을 삭제·수정하는 로직이 없다(logback 롤링 정리만). 업로드 객체에 SHA-256 첨부. 버킷 Retention Rule 이 최종 방어선 |

---

## 8. 운영자 후속 설정 (필수 — 코드 밖에서 해야 함)

아래는 애플리케이션이 할 수 없는 부분이다. **이걸 해야 "자격증명이 털려도 로그를 못 지운다"가 성립한다.**

### 8-1. 로그 전용 버킷 생성 + 버저닝 + Retention Rule

1. 로그 전용 버킷 생성 (예: `easyrent-logs`). 계약서 버킷과 분리해야 권한을 좁힐 수 있다.
2. **Object Versioning: Enabled** — 활성 파일 스냅샷을 매번 덮어쓰므로, 버저닝이 있어야 과거 스냅샷이 남는다. 버저닝이 없으면 최신본만 남고 중간 이력이 사라진다.
3. **Retention Rule 추가**: 기간 365일, **Rule Lock 적용(immutable)**.
   - Rule Lock 을 걸면 OCI 관리자 권한으로도 보존 기간 내 오브젝트를 삭제·덮어쓸 수 없다.
   - Lock 은 되돌릴 수 없으므로 기간을 신중히 정할 것(권장 365일).
4. 생성한 버킷명을 GitHub Secrets 의 `LOG_ARCHIVE_BUCKET` 에 넣는다. (비워두면 기존 `OCI_BUCKET_NAME` 을 그대로 쓴다)

### 8-2. 앱 OCI 사용자에게 PUT 만 허용 (DELETE 금지)

앱 서버가 털렸을 때 그 자격증명으로 버킷의 로그를 지우지 못하게 한다. 로그 전용 그룹/동적 그룹에 아래 정책을 건다.

```
Allow group easyrent-log-writers to use objects in compartment <compartment> where all {
  target.bucket.name = 'easyrent-logs',
  any {request.permission='OBJECT_CREATE', request.permission='OBJECT_INSPECT'}
}
```

- `OBJECT_CREATE` = PUT(업로드), `OBJECT_INSPECT` = HEAD/목록. **`OBJECT_DELETE` 와 `OBJECT_OVERWRITE` 는 부여하지 않는다.**
- 주의: 활성 파일 스냅샷은 같은 키로 다시 올리므로 덮어쓰기가 필요하다. 버저닝이 켜져 있으면 PUT 이 새 버전을 만들 뿐 기존 버전을 지우지 않으므로 `OBJECT_CREATE` 만으로 동작한다. (버저닝을 켜지 않으면 `OBJECT_OVERWRITE` 도 필요하고, 그만큼 방어력이 떨어진다 → **버저닝 필수**)
- 조회/포렌식용 읽기 권한은 별도 사람 계정 그룹에만 부여한다.

### 8-3. 확인 체크리스트

- [ ] `~/easyrent-spring/logs/easyrent.jsonl` 이 생성되고 커지는가
- [ ] 5분 후 로그에 `[LogArchive] 업로드 완료 ... sha256=...` 이 찍히는가
- [ ] 버킷에 `logs/be1/...`, `logs/be2/...` 가 모두 올라오는가 (노드 구분 확인)
- [ ] 버킷 버저닝 Enabled / Retention Rule Locked 상태인가
- [ ] 앱 자격증명으로 오브젝트 DELETE 가 **실패**하는가

---

## 9. 환경변수

| 변수 | 기본값 | 설명 |
|---|---|---|
| `LOG_DIR` | `/app/logs` | 로그 디렉터리 |
| `LOG_MAX_HISTORY` | `90` | 로컬 보존 일수 |
| `LOG_TOTAL_SIZE_CAP` | `10GB` | 로컬 총량 상한 |
| `LOG_MAX_FILE_SIZE` | `20MB` | 파일 하나 최대 크기(넘으면 롤링) |
| `LOG_NODE_NAME` | (호스트명) | `be1`/`be2` — 배포 워크플로가 노드별로 주입 |
| `LOG_ARCHIVE_ENABLED` | `true` | 오프박스 업로드 on/off |
| `LOG_ARCHIVE_CRON` | `0 */5 * * * *` | 업로드 주기 |
| `LOG_ARCHIVE_BUCKET` | (빈값) | 로그 전용 버킷. 비면 `OCI_BUCKET_NAME` |

---

## 10. PII 원칙

로그에 **평문 전화·계좌·이름·주민번호, 비밀번호, 토큰, OTP, API 키를 남기지 않는다.**

- 요청 로깅: 경로만. 쿼리스트링·바디 미기록.
- 인증 로그: 아이디(관리자 username) / userId 만. 비밀번호·OTP·토큰 미기록.
- 계약 검수 로그: contractId / isValid / 사유(120자 상한) 만. 문서 원문·파일명 미기록(파일명에 실명이 들어갈 수 있음).
- 결제 로그: paymentId / contractId / 상태 전이만. 금액·카드번호·계좌 미기록.
- 관리자 액션: 대상 ID 만. 주소·코멘트·사유 원문은 DB `admin_log` 에만 보관.
- 부득이하게 값을 남겨야 하면 반드시 `MaskingUtil` 을 쓴다. 원칙은 **"값 대신 ID"**.
