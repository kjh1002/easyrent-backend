# 인증 API 테스트 가이드

## 1. 소셜 로그인 구현 현황

### 백엔드 역할
- **Kakao/Naver OAuth를 직접 호출하지 않습니다.**
- 클라이언트(웹/앱)가 Kakao/Naver SDK로 로그인 후 받은 사용자 정보를 백엔드로 전달하는 구조입니다.
- 백엔드는 `provider`, `providerId`, `email`, `name` 등을 **받기만** 합니다.

### 실제 OAuth는 누가?
- **프론트엔드**에서 Kakao JavaScript SDK 또는 Naver Login SDK 사용
- 또는 **모바일 앱**에서 Kakao/Naver SDK 사용
- OAuth 완료 후 받은 사용자 정보를 백엔드 API로 전송

---

## 2. 회원가입 플로우 (3단계)

```
[1] SMS 인증번호 발송  →  [2] SMS 인증 확인 (verifyToken 발급)  →  [3] 회원가입
```

### Step 1: SMS 인증번호 발송
```http
POST /api/v1/auth/sms/send
Content-Type: application/json

{
  "phone": "01012345678"
}
```
- **주의**: 실제 SMS는 발송되지 않습니다. 서버 로그에 6자리 코드가 출력됩니다.
- Redis에 코드 저장, 3분 유효

### Step 2: SMS 인증 확인
```http
POST /api/v1/auth/sms/verify
Content-Type: application/json

{
  "phone": "01012345678",
  "code": "123456"   // Step 1 로그에서 확인한 코드
}
```
- 응답에 `verifyToken` 포함 (10분 유효)

### Step 3: 회원가입
```http
POST /api/v1/auth/signup
Content-Type: application/json

{
  "email": "test@example.com",
  "name": "홍길동",
  "phone": "01012345678",
  "birth": "1990-01-01",
  "provider": "KAKAO",
  "providerId": "kakao-user-id-12345",
  "verifyToken": "eyJhbGciOiJIUzI1NiJ9...",  // Step 2에서 받은 토큰
  "referralCode": ""   // 선택 (추천인 코드)
}
```
- 응답: `accessToken`, `refreshToken`, `user`

---

## 3. 로그인 플로우

이미 회원가입된 사용자만 로그인 가능합니다.

```http
POST /api/v1/auth/login
Content-Type: application/json

{
  "provider": "KAKAO",
  "providerId": "kakao-user-id-12345"   // 회원가입 시 사용한 providerId와 동일해야 함
}
```

---

## 4. Swagger로 테스트 (개발용 토큰 발급)

1. **dev 프로필**로 서버 실행: `./gradlew bootRun --args='--spring.profiles.active=dev'`
2. `http://localhost:8080/swagger-ui.html` 접속
3. **인증** > **[개발] 테스트 토큰 발급** 호출 → `accessToken` 획득
4. 우측 상단 **Authorize** 클릭 → `accessToken` 입력 (Bearer 없이 토큰만)
5. 이후 인증 필요한 API 테스트 가능

---

## 5. curl로 전체 플로우 테스트

```bash
# 1. SMS 발송
curl -X POST http://localhost:8080/api/v1/auth/sms/send \
  -H "Content-Type: application/json" \
  -d '{"phone":"01012345678"}'

# 2. 서버 로그에서 "dev: 123456" 형태로 코드 확인 후 인증
curl -X POST http://localhost:8080/api/v1/auth/sms/verify \
  -H "Content-Type: application/json" \
  -d '{"phone":"01012345678","code":"123456"}'
# 응답의 verifyToken 복사

# 3. 회원가입 (verifyToken을 위에서 받은 값으로 교체)
curl -X POST http://localhost:8080/api/v1/auth/signup \
  -H "Content-Type: application/json" \
  -d '{
    "email":"test@example.com",
    "name":"테스트유저",
    "phone":"01012345678",
    "birth":"1990-01-01",
    "provider":"KAKAO",
    "providerId":"test-kakao-id-001",
    "verifyToken":"여기에_verifyToken_붙여넣기"
  }'

# 4. 로그인
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"provider":"KAKAO","providerId":"test-kakao-id-001"}'
```

---

## 6. 필요한 환경

| 항목 | 설명 |
|------|------|
| MariaDB | localhost:3306, DB명 `easyrent` |
| Redis | localhost:6379 |
| 서버 | `./gradlew bootRun` |

---

## 7. 프론트엔드에서 실제 Kakao/Naver 로그인 연동 시

1. **Kakao Developers** (https://developers.kakao.com) 에서 앱 생성, REST API 키 발급
2. **Naver Developers** (https://developers.naver.com) 에서 앱 생성, Client ID/Secret 발급
3. 프론트엔드에서 각 SDK로 로그인 → 사용자 정보(이메일, 이름, providerId) 획득
4. 해당 정보를 `POST /api/v1/auth/social-callback` 또는 바로 `signup`/`login`에 사용

백엔드는 Kakao/Naver API 키가 필요 없습니다. 클라이언트가 검증된 정보를 전달하는 구조입니다.
