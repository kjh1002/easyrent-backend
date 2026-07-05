# easyrent 시크릿 / 환경변수 목록

이 레포는 시크릿을 **커밋하지 않습니다.** 모든 값은 GitHub Actions Secrets(또는 배포 서버 env)로 주입합니다.
`application.properties` 는 `${ENV_VAR}` 플레이스홀더 템플릿이며, 아래 값들이 런타임에 채워져야 합니다.

> 비고: easyrent는 zette dev와 **독립** 인스턴스입니다. 일부는 zette dev 값을 재사용해도 되고(Gemini/Apick/FSS 등 외부 무료/공유 키), 보안에 민감한 것(DB비번·JWT·암호화키)과 도메인 의존(OAuth 콜백)은 **새로 발급/생성**해야 합니다.

## A. Backend 런타임 시크릿 (Backend 레포 Actions Secrets)
| ENV | 설명 | 신규? |
|-----|------|------|
| `DB_PASSWORD` | MariaDB 비밀번호 | 🆕 새로 |
| `DB_URL` | (선택) 기본 `jdbc:mariadb://mariadb:3306/easyrent...` | 선택 |
| `DB_USERNAME` | (선택) 기본 root | 선택 |
| `JWT_SECRET` | JWT 서명키(256bit↑) | 🆕 새로 |
| `ENCRYPTION_KEY` | 계좌 암호화 키(64자) | 🆕 새로 |
| `ENCRYPTION_SALT` | 암호화 salt(32 hex) | 🆕 새로 |
| `GEMINI_API_KEY` | Google Gemini API 키 | ♻️ zette 재사용 가능 |
| `SOLAPI_API_KEY` / `SOLAPI_API_SECRET` / `SOLAPI_SENDER_NUMBER` | SMS(솔라피) | ♻️ 재사용 가능(발신번호 동일 시) |
| `SOLAPI_ALIMTALK_ENABLED` / `SOLAPI_ALIMTALK_PF_ID` / `SOLAPI_ALIMTALK_TPL_*` | 카카오 알림톡(솔라피) — pf-id·템플릿 8종(REMIND_D3/D1/DUE, PAYMENT_COMPLETE/FAIL/CANCELLED, TRANSFER_COMPLETE, LANDLORD_ACCOUNT) | 🆕 easyrent 카카오 채널 별도 발급(미설정 시 발송 안 함) |
| `APICK_API_KEY` | Apick(계좌실명조회 등) | ♻️ 재사용 가능 |
| `IAMPORT_IMP_CODE` / `IAMPORT_API_KEY` / `IAMPORT_API_SECRET` | 포트원(PG) | ❓ easyrent 가맹 별도면 신규 |
| `DANAL_MERCHANT_ID` / `DANAL_API_SECRET_KEY` | 다날 가맹점 ID + 서버 API 시크릿키 | ❓ 동일 가맹 재사용 or 신규 |
| `KAKAO_OAUTH_CLIENT_ID` / `KAKAO_REDIRECT_URI_PROD` | 카카오 로그인 | 🆕 easyrent 자체앱 |
| `NAVER_OAUTH_CLIENT_ID` / `NAVER_OAUTH_CLIENT_SECRET` / `NAVER_REDIRECT_URI_PROD` | 네이버 로그인 | 🆕 easyrent 자체앱 |
| `OCI_FINGERPRINT` / `OCI_TENANCY` / `OCI_USER` / `OCI_REGION` / `OCI_BUCKET_NAME` | OCI Object Storage | 🆕 새 계정 |
| `FSS_API_KEY` | 금융감독원 적금 OpenAPI | ♻️ 재사용 가능 |
| `REFERRAL_BASE_URL` / `ICON_BASE_URL` / `FRONTEND_REDIRECT_URI_PROD` | (선택) 도메인 | 선택(기본 easyrent) |

## B. Backend 파일 시크릿 (base64로 Secrets → 배포 시 파일로 복원)
| ENV(base64) | 복원 경로 | 신규? |
|-----|------|------|
| `FIREBASE_SA_JSON_B64` | `src/main/resources/firebase-service-account.json` | 🆕 새 FCM 프로젝트 권장 |
| `OCI_PRIVATE_KEY_PEM_B64` | `src/main/resources/oci/private-key.pem` | 🆕 새 계정 API 키 |

## C. Frontend 빌드 시크릿 (Frontend 레포 Actions Secrets, VITE_*)
| ENV | 설명 | 신규? |
|-----|------|------|
| `VITE_DANAL_CLIENT_KEY` | 다날 결제 SDK clientKey | ❓ 다날 가맹 따라 |
| `VITE_FIREBASE_VAPID_KEY` | FCM 웹푸시 VAPID | 🆕 새 FCM면 신규 |
| `VITE_JUSO_API_KEY` | (선택) 주소검색, 없으면 코드 fallback | 선택 |
| `VITE_API_BASE_URL` | API 베이스(보통 `/`) | 고정값 |
| `VITE_BRAND` | `easyrent` (시크릿 아님, 워크플로 고정) | - |

## D. Admin-Frontend 빌드 (Admin-Frontend 레포, VITE_*)
| ENV | 설명 |
|-----|------|
| `VITE_API_BASE_URL` | easyrent admin api 베이스 |
| `VITE_BRAND` | `easyrent` (워크플로 고정) |

## E. CI/배포 SSH 개인키 (노드별 — HA 토폴로지)
| ENV | 설명 | 레포 |
|-----|------|------|
| `DEPLOY_LB_KEY` | LB(점프) SSH 개인키 | Backend·Frontend·Admin |
| `DEPLOY_BE1_KEY` / `DEPLOY_BE2_KEY` / `DEPLOY_DB_KEY` | be1·be2·db SSH 개인키 | Backend |

> 호스트 IP·유저(ubuntu)는 시크릿 아님 — deploy.yml에 하드코딩. Backend는 LB를 점프해 be1·be2로 배포.
> 인프라 상수(비밀 아님): `DB_URL`, `DB_USERNAME=root`, `REDIS_HOST=10.0.1.31`, `REDIS_PORT` 도 deploy.yml 고정값.

---
진행 상태(누가 줬는지)는 Claude가 별도 메모리(`easyrent-secrets-checklist`)로 추적합니다.
