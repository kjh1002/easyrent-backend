# 계약서 업로드 Postman 테스트 가이드

## 허용 형식

- **JPG, JPEG, PNG** 이미지만 업로드 가능
- PDF 등 기타 형식은 `INVALID_FILE_TYPE` 에러 반환

---

## 1단계: 업로드 URL 발급

**POST** `http://localhost:8080/api/v1/contracts/upload-url`

### Params (Query)

| Key     | Value        | 설명                    |
|---------|--------------|-------------------------|
| fileName | contract.png | 확장자 검증용 (선택)    |

- dev 모드: Authorization 헤더 없이 요청 가능
- 운영: `Authorization: Bearer {access_token}` 필요

### 응답 예시

```json
{
  "uploadUrl": "https://objectstorage.ap-chuncheon-1.oraclecloud.com/...",
  "fileUrl": "https://objectstorage.ap-chuncheon-1.oraclecloud.com/n/.../o/contracts%2F1%2F...",
  "objectName": "contracts/1/kakao_12345_20260202143022.png",
  "expiresAt": "2026-02-02T14:00:00.000Z"
}
```

---

## 2단계: OCI에 이미지 PUT

**PUT** `{응답의 uploadUrl}`

### ⚠️ 중요: Body 타입 반드시 binary

| Body 타입 | 결과 |
|-----------|------|
| **binary** ✅ | 정상 업로드 - 이미지 열림 |
| form-data ❌ | 파일 손상 - 열 수 없음 |
| raw ❌ | JSON/텍스트가 저장됨 - 열 수 없음 |

**form-data나 raw 사용 시 OCI에 잘못된 데이터가 저장되어 다운로드해도 열 수 없음.**

### Body

- **binary** 선택 (반드시!)
- **Select File** → JPG 또는 PNG 이미지 파일 선택

### Headers

| Key           | Value          |
|---------------|----------------|
| Content-Type  | image/png      |
| 또는          | image/jpeg     |

### Postman 설정

1. Method: **PUT**
2. URL: 1단계 응답의 `uploadUrl` 그대로 붙여넣기
3. **Body** 탭 → **binary** 선택 → **Select File**로 이미지 선택
4. **Headers** 탭 → `Content-Type` = `image/png` 또는 `image/jpeg`
5. **Send** 클릭

---

## 3단계: 계약 생성

**POST** `http://localhost:8080/api/v1/contracts`

Body (raw JSON):

```json
{
  "landlordName": "홍길동",
  "propertyAddress": "서울시 강남구 테스트동 123",
  "rentAmount": 500000,
  "contractStartDate": "2026-02-01",
  "contractEndDate": "2027-01-31",
  "paymentType": "RECURRING",
  "paymentDay": 15,
  "contractFileUrl": "1단계_응답의_fileUrl"
}
```

---

## 4단계: 계약서 이미지 조회 (버킷 비공개 시)

### 사용자용 (본인 계약만)

**GET** `http://localhost:8080/api/v1/contracts/{contractId}/file-url`

- JWT 인증 필요
- **본인 계약만** 조회 가능 (다른 사용자 계약은 CONTRACT_NOT_FOUND)
- 응답의 `viewUrl`로 GET 요청 시 이미지 표시 (1시간 유효)

### 관리자용 (모든 계약)

**GET** `http://localhost:8080/api/v1/admin/contracts/{contractId}/file-url`

- `Authorization: Bearer {admin_access_token}` 필요 (ADMIN 역할)
- 관리자 페이지에서 **모든 사용자** 계약서 조회 가능
- 응답의 `viewUrl`로 GET 요청 시 이미지 표시 (1시간 유효)

### 관리자용 - 계약서 버전 목록 (업데이트 이력)

**GET** `http://localhost:8080/api/v1/admin/contracts/{contractId}/file-versions`

- 계약서 업데이트 이력 전체 조회 (버전 관리)
- 기존 이미지는 OCI에 유지되며 삭제되지 않음
- 응답: `[{ versionNumber, viewUrl, expiresAt }, ...]` (최신순)

---

## 파일명 형식

- **경로**: `contracts/{userId}/{providerId}_{yyyyMMddHHmmss}.{ext}`
- 예: `contracts/1/kakao_12345_20260202143022.png`
- providerId: 사용자 소셜 로그인 ID (특수문자는 `_`로 치환)
