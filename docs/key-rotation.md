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
- **이중키 복호화**: 암호화는 항상 현재 키(`ENCRYPTION_KEY`)로 한다. 복호화는 현재 키로 먼저 시도하고,
  실패하면 이전 키(`ENCRYPTION_PREVIOUS_KEY`, 설정된 경우)로 재시도한다.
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

### ① 새 키 생성 (운영자 로컬)

```bash
openssl rand -hex 32   # 새 ENCRYPTION_KEY
```

**salt 는 새로 만들지 않는다.** 기존 `ENCRYPTION_SALT` 를 그대로 유지한다
(salt 를 바꾸면 이전 키로도 기존 데이터를 복호화할 수 없어 전 건 유실).

### ② GitHub Secrets 설정

| Secret | 값 |
|---|---|
| `ENCRYPTION_PREVIOUS_KEY` | **기존** `ENCRYPTION_KEY` 값 (복사해 둘 것) |
| `ENCRYPTION_KEY` | ①에서 만든 새 키 |
| `ENCRYPTION_KEY_VERSION` | 기존 버전 + 1 (예: 1 → 2) |
| `ENCRYPTION_SALT` | 변경하지 않음 |

> 기존 `ENCRYPTION_KEY` 를 먼저 어딘가에 안전하게 복사한 뒤 덮어쓸 것.
> 구키를 잃어버리면 아직 재암호화되지 않은 데이터를 복구할 수 없다.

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
| `global/config/EncryptionConfig.java` | `textEncryptor`(현재 키, @Primary) / `previousTextEncryptor`(이전 키, previous-key 설정 시에만 등록) |
| `global/service/EncryptionService.java` | 암호화(현재 키) · 복호화(현재 키 → 이전 키 폴백), `getCurrentKeyVersion()` |
| `global/batch/KeyRotationBatch.java` | 재암호화 배치 (`rotate()` 는 처리/실패 건수를 반환) |
| `domain/v1/user/entity/BankAccount.java` | `key_version` (NOT NULL, 기본 1) |
| `domain/v1/contract/entity/Contract.java` | `key_version` (NULL 허용, NULL = 1) |
