# 이지렌트(EasyRent) — Backend

월세를 카드로 결제하면 임대인 계좌로 송금해 주는 월세 납부 서비스 **이지렌트**의 API 서버입니다.
2026년 6월부터 운영 중이며, 저는 백엔드·인프라·보안을 맡고 있습니다.

> **공개용 사본입니다.** 원본은 회사 비공개 레포입니다. 운영 서버 주소·도메인·식별자와 개인정보는 예시 값(`easyrent.example.com`, `203.0.113.10` 등)으로 바꿨고, 커밋 내역은 병합 커밋을 빼고 메시지 표기를 통일했습니다. 커밋 단위·날짜·작성자는 원본 그대로입니다. 열람용으로 공개하며 사용 허가(라이선스)는 없습니다.

| | |
|---|---|
| 기간 | 2026.06 ~ (운영 중) |
| 구성 | [Backend](https://github.com/kjh1002/easyrent-backend) · [Frontend](https://github.com/kjh1002/easyrent-frontend) · [Admin](https://github.com/kjh1002/easyrent-admin) |
| 스택 | Java 21 · Spring Boot 4 · MariaDB(Flyway) · Redis · OCI(Object Storage·KMS) · Docker · GitHub Actions |
| 개발 | 2명(커밋 기준) — kjh1002 179개 중 145개, ohige01 34개 |

## 맡은 일

- **계정 탈취로 이어질 수 있던 로그인 경로를 없앴습니다.** 소셜 계정 식별값만 보내면 검증 없이 토큰이 발급되던 공개 API였습니다. 같은 보안 점검에서 드러난 웹훅 위조, 인증번호와 관리자 로그인 무차별 대입, 남의 계약 파일 열람 문제도 함께 막았습니다.
- **계좌번호 암호화 키를 서버에서 떼어 냈습니다.** 암호화를 AES-256-GCM으로 바꾸고 마스터 키는 OCI KMS(HSM)에만 두는 봉투 암호화로 옮겼습니다. 기존 데이터는 그대로 읽고, 키 버전을 올리면 배치가 새 방식으로 다시 암호화합니다. 절차는 [docs/key-rotation.md](docs/key-rotation.md)에 있습니다.
- **개인정보를 본 기록이 남지 않으면 보여 주지 않습니다.** 관리자가 민감정보를 열람할 때마다 감사 로그를 남기고, 기록에 실패하면 응답을 막습니다. 탈퇴 회원 정보는 30일 보관을 없애고 바로 파기합니다.
- **실패한 배포가 서비스를 내리지 못하게 했습니다.** 기동에 실패하면 이전 릴리스로 자동 복귀하고, KMS에 닿지 않으면 기존 컨테이너를 내리기 전에 배포를 멈춥니다. 클라우드 DNS 갱신 지연으로 서버가 뜨지 못한 장애를 겪고 넣었습니다.
- **배포 전송량을 155MB에서 약 0.9MB로 줄였습니다.** jar를 통째로 두 노드에 보내 145초가 걸리던 것을, 라이브러리와 코드 계층을 나눠 평소에는 코드만 보내도록 바꿨습니다.
- **장애를 사람보다 먼저 알리게 했습니다.** 로그와 지표를 모으고, 오류·결제·계약서 검수 알림을 채널별로 나눠 보내며 같은 알림은 묶고 개인정보는 가립니다. 구성은 [docs/observability.md](docs/observability.md)와 [docs/alerting.md](docs/alerting.md)에 있습니다.

---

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
# 1. 저장소 클론
git clone git@github.com:easyrent-develop/Backend.git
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
cd ~/workspace/easyrent-Backend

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
