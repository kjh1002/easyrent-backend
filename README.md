# Zette Backend

## 🚀 시작하기

### 필수 요구사항

- Java 21
- Gradle 9.2+
- MariaDB (로컬: root/0000)
- Redis (Docker)
- Git

### Redis 실행 (Docker)

```bash
# Redis 컨테이너 실행 (루프백에만 바인딩)
docker run -d --name easyrent-redis -p 127.0.0.1:6379:6379 \
  redis:7-alpine redis-server --appendonly yes

# 로그 확인
docker logs -f easyrent-redis
```

> **`REDIS_HOST=localhost` 를 함께 지정해야 한다.**
> `application.properties` 의 기본값은 `redis` 인데, 이건 도커 네트워크 안에서만
> 유효한 이름이라 호스트 머신에서 앱을 실행하면 이름 해석에 실패한다.
> (운영은 배포 워크플로가 `REDIS_HOST=10.0.1.31` 을 주입하므로 무관하다.)

### 최초 클론 및 설정
```bash
# 1. 저장소 클론 (서브모듈 포함)
git clone --recurse-submodules git@github.com:zette-develop/Backend.git
cd Backend

# 2. Git hooks 설치
./gradlew installGitHooks

# 3. 빌드 확인
./gradlew clean build -x test

# 4. 서버 실행
./gradlew bootRun
```

### 이미 클론한 경우 서브모듈 초기화
```bash
# 서브모듈이 비어있다면
git submodule init
git submodule update
```

---

## 📝 개발 워크플로우

### 일반적인 개발 작업
```bash
# 1. 최신 코드 받기
git pull origin main
git submodule update --remote  # 설정 파일도 최신으로

# 2. 코드 작성

# 3. 코드 포맷팅 (자동)
./gradlew spotlessApply

# 4. 빌드 확인
./gradlew clean build -x test

# 5. 커밋 (형식 자동 검사됨)
git add .
git commit -m "[FEAT] 새로운 기능 추가"
git push origin main
```

### 커밋 메시지 규칙

Git hooks가 자동으로 검사합니다. 형식을 따라야 합니다:
```
[TYPE] 커밋 메시지

예시:
[FEAT] 사용자 회원가입 API 추가
[FIX] 로그인 버그 수정
[DOCS] README 업데이트
```

**사용 가능한 TYPE:**
- `[FEAT]` - 새로운 기능
- `[FIX]` - 버그 수정
- `[DOCS]` - 문서 수정
- `[STYLE]` - 코드 포맷팅
- `[REFACTOR]` - 리팩토링
- `[TEST]` - 테스트 코드
- `[CHORE]` - 빌드, 설정 변경
- `[PERF]` - 성능 개선
- `[CI]` - CI 설정
- `[BUILD]` - 빌드 시스템
- `[REVERT]` - 되돌리기
- `[INIT]` - 초기 설정

---

## 🔐 설정 파일 관리 (중요!)

프로젝트는 **서브모듈**을 사용하여 민감한 설정 파일을 분리 관리합니다.

### 구조
```
Backend/                          # 메인 저장소
└── src/main/resources/          # Backend-Config 서브모듈 (Private)
    └── application.properties   # DB 비밀번호, API 키 등
```

### 설정 파일 수정 방법
```bash
# 1. Backend 프로젝트 디렉토리에서
cd ~/workspace/zette/backend

# 2. 서브모듈로 이동
cd src/main/resources

# 3. application.properties 수정
vim application.properties
# 또는
code application.properties

# 4. Backend-Config 저장소에 커밋 & 푸시
git add application.properties
git commit -m "[FIX] DB 설정 변경"
git push origin main

# 5. Backend 프로젝트로 돌아가기
cd ../..

# 6. 서브모듈 포인터 업데이트
git add src/main/resources
git commit -m "[CHORE] 설정 파일 업데이트"
git push origin main
```

### 다른 팀원이 설정 변경사항 받기
```bash
# Backend 프로젝트 디렉토리에서
git pull origin main
git submodule update --remote
```

### ⚠️ 주의사항

- `application.properties`는 **절대로** Backend 저장소에 직접 커밋하지 마세요
- DB 비밀번호, API 키 등 민감 정보는 Backend-Config에만 관리
- Backend-Config 저장소는 **Private**으로 유지
- 서브모듈 수정 후 반드시 Backend 프로젝트에서도 커밋 필요

---

## 🛠️ 유용한 Gradle 명령어
```bash
# 코드 포맷팅 자동 적용
./gradlew spotlessApply

# 코드 포맷팅 체크만
./gradlew spotlessCheck

# 테스트 제외하고 빌드
./gradlew clean build -x test

# 테스트 포함 빌드
./gradlew clean build

# 서버 실행
./gradlew bootRun

# 테스트 커버리지 확인
./gradlew test jacocoTestReport
open build/reports/jacoco/test/html/index.html
```

---

## 📚 기술 스택

- [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) - Redis, JWT, OCI Object Storage 등 기술 선택 이유

- **Framework**: Spring Boot 4.0.2
- **Language**: Java 21
- **Build Tool**: Gradle 9.2
- **Database**: MariaDB
- **ORM**: Spring Data JPA
- **API Documentation**: Swagger (SpringDoc OpenAPI 2.8.1)
- **Payment**: 포트원 (구 아임포트)
- **Code Quality**: Spotless, JaCoCo

---

## 👤 관리자 설정

Admin API (`/api/v1/admin/**`)는 `role=ADMIN`인 사용자만 접근할 수 있습니다.

### 관리자 계정 생성

DB에서 기존 사용자의 `role` 컬럼을 `ADMIN`으로 변경합니다:

```sql
UPDATE users SET role = 'ADMIN' WHERE id = 1;
```

또는 회원가입 후 수동으로 업데이트합니다.

---

## 🐛 트러블슈팅

### 서브모듈이 비어있어요
```bash
git submodule init
git submodule update
```

### Git hooks가 작동 안 해요
```bash
./gradlew installGitHooks
```

### 커밋이 안 돼요 (형식 오류)
```
# 올바른 형식으로 다시 커밋
git commit -m "[FEAT] 기능 설명"
```

### 설정 파일이 없어요
```bash
# Backend-Config 접근 권한 확인
# Organization 소유자에게 권한 요청
```<!-- CI/CD test: 2026-04-27T08:51:21Z -->
