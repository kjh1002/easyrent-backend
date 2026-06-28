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

## 3. 키 로테이션 후 조치

1. 배치 실행 후 로그에서 **새 키** 확인 (또는 배포 파이프라인에서 자동 반영)
2. `application.properties`의 `encryption.key`를 새 키로 변경
3. **애플리케이션 재시작**

---

## 4. dev 환경

- `encryption.key` 미설정 시: no-op (평문 저장, 테스트용)
- `encryption.key-rotation.enabled=false`: 키 로테이션 비활성화
