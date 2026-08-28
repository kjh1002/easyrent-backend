# 아키텍처 및 기술 선택

## Redis 사용 이유

### 왜 Redis를 쓰는가

SMS 인증번호 발송/검증에 Redis를 사용한다.

- **임시 데이터**: 인증번호는 3분(180초) 후 만료되는 일회용 데이터
- **빠른 만료**: TTL(Time To Live)로 자동 삭제, DB 정리 작업 불필요
- **Rate Limit**: 같은 전화번호로 60초 내 재요청 차단 (Redis 키로 제어)
- **DB 부하 감소**: MariaDB에 저장하면 만료된 데이터 정리, 인덱스 관리 등 부담

### Redis에 저장하는 데이터

| 키 패턴 | 용도 | TTL |
|---------|------|-----|
| `sms:verify:{phone}` | 인증번호 저장 | 180초 |
| `sms:ratelimit:{phone}` | 재요청 차단 | 60초 |

### Redis 없이 실행 시

SMS 인증 API(`/api/v1/auth/sms/send`, `/api/v1/auth/sms/verify`) 호출 시 Redis 연결 오류가 발생한다.  
로컬 개발 시 Redis 컨테이너를 먼저 띄우고 `REDIS_HOST=localhost` 를 지정해야 한다(README 참고).

### "Could not safely identify store assignment" 로그

Spring Data가 JPA와 Redis를 동시에 사용할 때, JPA Repository들이 Redis용이 아님을 판별하며 INFO 로그를 남긴다.  
**에러가 아니라 정상 동작**이며, 무시해도 된다.

---

## MariaDB

- 사용자, 계약, 결제, 쿠폰 등 영구 데이터 저장
- JPA/Hibernate로 스키마 자동 생성
- `BaseTimeEntity`로 `createdAt`, `updatedAt` 자동 관리

---

## JWT

- **Access Token**: API 인증용 (기본 1시간)
- **Refresh Token**: Access Token 갱신용 (기본 7일), DB에 저장 후 로그아웃 시 무효화
- **Verify Token**: SMS 인증 완료 후 회원가입/아이디 찾기 시 사용 (10분)

---

## OCI Object Storage

- 계약서 이미지 업로드 (jpg, png만 허용, 20MB 제한)
- **Presigned URL(PAR) 방식**: `POST /api/v1/contracts/upload-url`로 업로드 URL 발급 후 클라이언트가 OCI에 직접 PUT
- `oci.config.*`, `bucket.name` 미설정 시 업로드 URL 발급 시 오류

---

## dev 프로필

- `DevBypassAuthFilter`: Authorization 헤더 없을 때 테스트용 사용자(ADMIN)로 자동 인증
- `DevAuthController`: `/api/v1/auth/dev-token`으로 토큰 발급
- Swagger, 관리자 HTML(`/admin.html`)에서 토큰 없이 API 테스트 가능
