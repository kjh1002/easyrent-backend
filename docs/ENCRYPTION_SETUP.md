# 계좌번호 암호화 및 키 로테이션 가이드

## 개요

- **계좌번호**: DB 저장 시 AES-256 암호화
- **키 로테이션**: 90일 주기로 전체 재암호화 (매월 1일 새벽 3시)
- **실무**: Vault/Secrets Manager 연동 권장

---

## 1. 초기 설정

### 1) 키·Salt 생성

```java
// Spring Security Crypto
String key = KeyGenerators.string().generateKey() + KeyGenerators.string().generateKey();
String salt = KeyGenerators.string().generateKey();
```

### 2) application.properties

```properties
encryption.key=생성한_키_32자_이상
encryption.salt=생성한_salt_16자_이상
encryption.key-rotation.enabled=true
encryption.key-rotation.cron=0 0 3 1 * ?
```

---

## 2. API

| Method | Path | 설명 |
|--------|------|------|
| POST | /api/v1/users/me/bank-accounts | 계좌 등록 (암호화 저장) |
| GET | /api/v1/users/me/bank-accounts | 계좌 목록 (마스킹 응답) |
| DELETE | /api/v1/users/me/bank-accounts/{id} | 계좌 삭제 |

---

## 3. 키 로테이션

**[docs/key-rotation.md](key-rotation.md) 참고 (이 문서가 최신 절차).**

요약: 코드는 키를 생성하지 않는다. 운영자가 새 키를 만들어 `ENCRYPTION_KEY`(새 키) /
`ENCRYPTION_PREVIOUS_KEY`(기존 키) / `ENCRYPTION_KEY_VERSION`(기존+1) 을 주입하고 배포하면,
앱은 이중키로 구키 데이터도 계속 복호화하고 `KeyRotationBatch` 가 매일 03:30 에 점진적으로 재암호화한다.
전 건 마이그레이션 완료 후 `ENCRYPTION_PREVIOUS_KEY` 를 제거한다. **salt 는 절대 바꾸지 않는다.**

---

## 4. dev 환경

- `encryption.key` 미설정 시: no-op (평문 저장, 테스트용)
- `encryption.key-rotation.enabled=false`: 키 로테이션 비활성화
