# 암호키 로테이션 운영 런북 (이중키 방식)

> ## ⚠️ 먼저 수동으로 적용해야 할 스키마 변경
>
> ```sql
> ALTER TABLE contracts ADD COLUMN key_version INT NULL;
> ```
>
> 이 컬럼이 없으면 계약 조회/저장과 로테이션 배치가 모두 실패한다. **배포 전에** 반드시 적용할 것.
> (`bank_accounts.key_version` 은 이미 존재한다.)

---

## 1. 설계 요약

- **코드는 키를 생성하지 않는다.** 키는 운영자가 만들어 시크릿(환경변수)으로 주입한다.
- **키 보관(OCI KMS 봉투 암호화)**: `ENCRYPTION_KMS_KEY_ID`·`ENCRYPTION_KMS_CRYPTO_ENDPOINT`(GitHub 변수)가 설정돼 있으면
  데이터 키를 OCI Vault `easyrent-vault` 의 마스터 키 `easyrent-account-master`(HSM)로 감싸 `app_settings.encryption_wrapped_dek`
  에 저장하고, 기동할 때 KMS 로 풀어 메모리에만 둔다. 서버 권한은 정책 `easyrent-kms`(동적 그룹 `easyrent-be`, 이 키만 사용).
  이때 `ENCRYPTION_KEY` 는 예전 데이터 복호화에만 쓰인다. 마스터 키 교체는 OCI 콘솔에서 키를 회전한 뒤 감싼 키 행을 지우고
  `ENCRYPTION_KEY_VERSION` 을 올리는 절차가 필요하다(지우기 전에 재암호화가 끝났는지 확인).
- **기동 시 KMS 의존**: 데이터 키를 풀지 못하면 서버는 기동하지 않는다(12초 간격 5회 재시도 후 실패). 이전 버전도 같은 키가
  필요하므로 KMS 에 닿지 못하는 동안에는 되돌릴 버전이 없다.
- **배포 사전 점검**: 배포는 돌고 있는 컨테이너를 내리기 전에 새 이미지를 `--kms-preflight` 로 한 번 실행해(DB 에서 감싼 키를 읽어
  KMS 로 풀어 보기만 한다) 실패하면 코드 레이어·`.env`·이미지를 되돌리고 중단한다. 기존 컨테이너는 그대로 서비스한다.
  수동 확인: 노드에서 `docker compose run --rm --no-deps -T -e LOG_DIR=/tmp/preflight-logs spring --kms-preflight`.
- **기동 실패 알림**: 기동에 실패하면 종료 직전에 Discord 시스템 채널로 원인을 알린다(`StartupFailureAlert`). 재시작이 반복돼도
  같은 노드는 30분에 한 번만 알리고(`logs/.startup-failure-alert` 표식), 기동에 성공하면 표식을 지운다. 배포와 무관한 재시작
  (장애·재부팅) 때 KMS 가 안 되는 경우는 이 알림으로 알게 되며, 컨테이너가 계속 재시도하므로 KMS 가 돌아오면 스스로 뜬다.
- **DNS 대비(2026-11-30 장애)**: 리전 DNS 영역의 네임서버 일부(Akamai 쪽)가 갱신이 멈춰 새 Vault 주소를 없는 이름으로 답했고,
  재귀 DNS 가 그 답을 받는 동안 기동이 실패했다. `KmsDnsResolver` 가 시스템 DNS 실패 시 영역의 권한 네임서버들에 직접 물어
  하나라도 아는 서버의 답을 쓴다. 접속은 원래 호스트 이름으로 TLS 검증을 하므로 주소가 잘못돼도 다른 서버와 통신하지 않는다.
  확인: `dig +norec @ns1.p200.dns.oraclecloud.net <vault>-crypto.kms.<region>.oci.oraclecloud.com` 와
  `dig +norec @a1-143.akam.net ...` 의 답과 SOA 일련번호를 비교한다.
- **암호화 방식**: AES-256-GCM(`Encryptors.delux`). 예전에 AES-256-CBC 로 저장된 값도 읽을 수 있고,
  `ENCRYPTION_KEY_VERSION` 을 1 올려 배포하면 배치가 키는 그대로 둔 채 전부 GCM 으로 다시 암호화한다.
- **이중키 복호화**: 암호화는 항상 현재 키(`ENCRYPTION_KEY`)로 한다. 복호화는 현재 키 GCM → 이전 키 GCM →
  현재 키 CBC → 이전 키 CBC 순으로 시도한다(이전 키는 `ENCRYPTION_PREVIOUS_KEY` 가 설정된 경우만).
  → 키를 교체해도 재암호화가 끝나기 전까지 서비스는 정상 동작한다.
- **키 버전**: 각 행에 `key_version` 을 기록한다. 배치는 `key_version` 이 현재 버전(`ENCRYPTION_KEY_VERSION`)과
  다른 행만 골라 복호화 → 현재 키로 재암호화 → `key_version` 갱신을 수행한다. `key_version IS NULL` 은 1 로 간주한다.
- **대상 테이블/컬럼**
  - `bank_accounts.encrypted_account_number` (deleted = false)
  - `contracts.landlord_account_number` (deleted = false, 값이 있는 행만)
- **배치 스케줄**: 매일 03:30 (`encryption.key-rotation.cron=0 30 3 * * *`).
  재암호화 대상이 0건이면 로그도 남기지 않고 즉시 종료하므로 상시 활성(`enabled=true`)이어도 안전하다.
- **멱등**: 이미 현재 버전인 행은 조회 자체에서 제외된다. 몇 번을 다시 실행해도 결과가 같다.
- 실패 건은 건별로 건너뛰고 로그(테이블명 + id + 예외 타입)만 남긴다. 평문·키·암호문은 절대 로깅하지 않는다.
  실패한 행은 버전이 갱신되지 않으므로 다음 실행에서 자동 재시도된다.

## 2. 환경변수

| 변수 | 필수 | 설명 |
|---|---|---|
| `ENCRYPTION_KEY` | O | 현재 키. 신규 암호화에 사용 |
| `ENCRYPTION_SALT` | O | salt (hex). **절대 변경 금지** |
| `ENCRYPTION_PREVIOUS_KEY` | X | 이전 키. 로테이션 진행 중에만 설정, 완료 후 제거 |
| `ENCRYPTION_KEY_VERSION` | X | 현재 키 버전. 기본 1. 키 교체 시 +1 |
| `ENCRYPTION_KEY_ROTATION_ENABLED` | X | 배치 활성화. 기본 `true` |

## 3. 로테이션 절차

### ①-0. 기존 키 확보 (덮어쓰기 전 **필수**)

> GitHub Secrets 는 **한 번 저장하면 값을 다시 볼 수 없다**(웹 UI·API 모두).
> 따라서 `ENCRYPTION_KEY` 를 덮어쓰기 **전에** 현재 값을 반드시 확보해 둬야 한다.
> 확보 못 한 채 덮어쓰면, 아직 재암호화되지 않은 데이터는 **영구 복구 불가**.

현재 운영 중인 키는 **배포 서버의 `.env`** 에 있다(= 사실상 유일한 원본).

```bash
# 1) be1/be2 의 키가 동일한지 먼저 확인 (값을 화면에 띄우지 않고 해시로만 비교)
for N in easyrent-be1 easyrent-be2; do
  echo -n "$N: "; ssh $N 'grep "^ENCRYPTION_KEY=" ~/easyrent-spring/.env | sha256sum | cut -c1-16'
done
# → 두 해시가 같아야 정상. 다르면 중단하고 원인 파악.

# 2) 기존 키를 클립보드로만 복사 (화면·셸 히스토리에 남기지 않음)
ssh easyrent-be1 'grep "^ENCRYPTION_KEY=" ~/easyrent-spring/.env | cut -d= -f2-' | tr -d "\n" | pbcopy
```

3) 클립보드 내용을 **비밀번호 관리자에 저장**한다.
   - 이름 예: `easyrent ENCRYPTION_KEY (v1, 2026-07까지 사용)`
   - ⚠️ 카카오톡·슬랙·메모앱·이메일·깃 커밋에 붙여넣지 말 것.

### ①. 새 키 생성 (운영자 로컬)

```bash
# 새 키를 클립보드로만 생성 (화면에 노출 안 함)
openssl rand -hex 32 | tr -d "\n" | pbcopy
```

→ 클립보드 값을 **비밀번호 관리자에 먼저 저장**한다 (`easyrent ENCRYPTION_KEY (v2, 2026-07~)`).
저장 전에 클립보드를 덮어쓰면 새 키를 잃는다.

**salt 는 새로 만들지 않는다.** 기존 `ENCRYPTION_SALT` 를 그대로 유지한다
(salt 를 바꾸면 이전 키로도 기존 데이터를 복호화할 수 없어 전 건 유실).

### ②. GitHub Secrets 설정

최종 상태는 다음과 같아야 한다.

| Secret | 값 |
|---|---|
| `ENCRYPTION_PREVIOUS_KEY` | **기존(구)** 키 — ①-0 에서 확보한 값 |
| `ENCRYPTION_KEY` | ① 에서 만든 **새 키** |
| `ENCRYPTION_KEY_VERSION` | 기존 버전 + 1 (예: 1 → 2) |
| `ENCRYPTION_SALT` | **변경하지 않음** |

**방법 A — 웹 UI** (권장: 눈으로 확인하며 진행)

1. GitHub → 저장소 `easyrent-develop/Backend` → **Settings**
2. 좌측 **Secrets and variables → Actions**
3. `ENCRYPTION_PREVIOUS_KEY` → **New repository secret** 으로 새로 만들고, **①-0 의 구키**를 붙여넣기
4. `ENCRYPTION_KEY` → 우측 **연필(Update)** 아이콘 → **① 의 새 키**로 덮어쓰기
5. `ENCRYPTION_KEY_VERSION` → **Update** → `2` 입력

**방법 B — CLI** (값이 화면·히스토리에 남지 않음)

```bash
# 구키 → PREVIOUS (서버 .env 에서 직접 파이프, 화면 출력 없음)
ssh easyrent-be1 'grep "^ENCRYPTION_KEY=" ~/easyrent-spring/.env | cut -d= -f2-' | tr -d "\n" \
  | gh secret set ENCRYPTION_PREVIOUS_KEY -R easyrent-develop/Backend

# 새 키 → KEY (비밀번호 관리자에 저장한 뒤, 클립보드에서 바로 등록)
pbpaste | tr -d "\n" | gh secret set ENCRYPTION_KEY -R easyrent-develop/Backend

# 버전 +1
echo -n "2" | gh secret set ENCRYPTION_KEY_VERSION -R easyrent-develop/Backend

# 등록 확인 (값은 안 보이고 갱신 시각만 표시됨)
gh secret list -R easyrent-develop/Backend | grep ENCRYPTION
```

> ✅ 진행 전 체크리스트
> - [ ] 구키를 비밀번호 관리자에 저장했다
> - [ ] 새 키를 비밀번호 관리자에 저장했다
> - [ ] `ENCRYPTION_SALT` 는 건드리지 않았다
> - [ ] 아래 백업을 떠 뒀다
>
> ```bash
> # 암호문 백업 (문제 시 원복용). 파일 권한 주의, 작업 종료 후 삭제.
> ssh easyrent-db 'docker exec mariadb sh -c "mariadb -uroot -p\$MARIADB_ROOT_PASSWORD easyrent -e \
>   \"SELECT id, key_version, landlord_account_number FROM contracts WHERE landlord_account_number IS NOT NULL;\""' \
>   > ~/enc-backup-$(date +%Y%m%d).tsv && chmod 600 ~/enc-backup-*.tsv
> ```

### ③ 배포

배포 직후부터:
- 신규/수정 데이터는 새 키 + 새 버전으로 저장된다.
- 기존 데이터는 이전 키로 복호화되어 정상 조회된다.

### ④ 배치가 점진적으로 재암호화

다음 03:30 배치에서 100건씩 재암호화한다. 즉시 돌리고 싶다면 애플리케이션을 재시작하지 말고
스케줄 시각을 기다리거나, `KeyRotationBatch.rotate()` 를 호출하는 임시 트리거를 사용한다
(관리자 API 는 아직 없음).

진행 확인 SQL:

```sql
-- 계좌
SELECT COALESCE(key_version, 1) AS key_version, COUNT(*)
FROM bank_accounts
WHERE deleted = false
GROUP BY COALESCE(key_version, 1);

-- 계약
SELECT COALESCE(key_version, 1) AS key_version, COUNT(*)
FROM contracts
WHERE deleted = false AND landlord_account_number IS NOT NULL
GROUP BY COALESCE(key_version, 1);
```

애플리케이션 로그에서 `키 로테이션 시작 / 진행 / 완료` 를 확인할 수 있다.

### ⑤ 완료 후 이전 키 제거

위 SQL 결과가 **모두 새 버전 한 줄**이 될 때까지 기다린 뒤:

1. `ENCRYPTION_PREVIOUS_KEY` 시크릿을 빈 값으로 두거나 삭제
2. 재배포

이제 이전 키는 어디에도 남지 않는다.

## 4. 주의사항

- **salt 는 절대 바꾸지 않는다.** 현재 키와 이전 키가 같은 salt 를 공유한다. salt 를 바꾸면 구키 복호화가 불가능해진다.
- **구키를 지우기 전에 반드시 ④의 SQL 로 잔여 건이 0인지 확인한다.** 특히 `deleted = true` 인 행은 배치 대상이 아니므로,
  나중에 복원해서 읽어야 할 데이터가 있다면 구키를 별도로 보관해 둘 것.
- 배치는 청크(100건) 단위 트랜잭션이다. 중간에 프로세스가 죽어도 이미 커밋된 청크는 유지되고, 남은 건은 다음 실행에서 이어서 처리된다.
- `ENCRYPTION_KEY_VERSION` 만 올리고 키를 바꾸지 않아도 동작한다(같은 키로 재암호화 + 버전 갱신). 무해하지만 불필요한 부하이므로 피할 것.

## 5. 롤백

재암호화가 진행되던 중 새 키를 되돌려야 한다면:

1. `ENCRYPTION_KEY` ← 이전 키, `ENCRYPTION_PREVIOUS_KEY` ← 새 키 (두 값을 서로 맞바꾼다)
2. `ENCRYPTION_KEY_VERSION` ← 다시 +1 (예: 2 → 3. **되돌리지 말고 올린다.** 버전은 단조 증가여야 이미 새 키로 암호화된 행이 재암호화 대상으로 잡힌다)
3. 재배포 → 배치가 다시 전 건을 이전 키로 재암호화

키를 아예 손대지 않고 배치만 멈추려면 `ENCRYPTION_KEY_ROTATION_ENABLED=false` 로 배포한다
(이 경우에도 이중키 복호화는 계속 동작하므로 서비스에는 영향이 없다).

## 6. 관련 코드

| 파일 | 역할 |
|---|---|
| `global/config/EncryptionConfig.java` | `textEncryptor`(현재 키 GCM, @Primary) |
| `global/service/EncryptionService.java` | 암호화(현재 키 GCM) · 복호화(이전 키·CBC 폴백), `getCurrentKeyVersion()` |
| `global/batch/KeyRotationBatch.java` | 재암호화 배치 (`rotate()` 는 처리/실패 건수를 반환) |
| `domain/v1/user/entity/BankAccount.java` | `key_version` (NOT NULL, 기본 1) |
| `domain/v1/contract/entity/Contract.java` | `key_version` (NULL 허용, NULL = 1) |
