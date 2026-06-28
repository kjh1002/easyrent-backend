# API 연동 맵

프론트 화면 ↔ 사용 API ↔ 백엔드 엔드포인트 매핑.  
피그마 화면명은 **화면(피그마)** 컬럼과 동일하게 맞추면 연동·추적이 쉽습니다.

---

## 요약 테이블

| 화면(피그마) | 프론트 페이지 | 프론트 API 모듈 | 백엔드 엔드포인트 | 상태 |
|-------------|---------------|-----------------|-------------------|------|
| Home | `pages/Home.jsx` | contracts, pay, ad/notification | 아래 상세 참고 | 일부 연동 |
| Auth (로그인) | `pages/auth/Auth.jsx` | user/login.js | `GET /api/v1/auth/oauth/authorize-url/{provider}` | ✅ 연동됨 |
| SignUp (회원가입) | `pages/auth/SignUp.jsx` | user/phone.js, user/signup.js | `POST /api/v1/auth/sms/send`, `sms/verify`, `signup` | 더미 |
| My | `pages/My.jsx` | user/info.js | `GET /api/v1/users/me` | 더미 |
| MyDetail | `pages/MyDetail.jsx` | user/info.js | `GET /api/v1/users/me` | 더미 |
| Invite (초대) | `pages/Invite.jsx` | user/invite.js | `GET /api/v1/users/me/referral` | 더미 |
| Benefit (혜택) | `pages/Benefit.jsx` | user/point.js, ad/notification.js | `GET /api/v1/points`, 쿠폰/이벤트 등 | 더미 |
| Point (포인트) | `pages/Point.jsx` | user/point.js | `GET /api/v1/points` | 더미 |
| Coupon (쿠폰) | `pages/Coupon.jsx` | user/coupon.js, user/fee.js | `GET /api/v1/coupons`, 수수료(백엔드 확인) | 더미 |
| Alarm (알림) | `pages/Alarm.jsx` | user/alarm.js | `GET /api/v1/notifications`, `PATCH /api/v1/notifications/{id}/read` | 더미 |
| AlarmSetting | `pages/AlarmSetting.jsx` | user/alarm.js | `GET/PATCH /api/v1/users/me/notification-settings` | 더미 |
| Counsel (고객센터) | `pages/Counsel.jsx` | counsel/FAQ.js, counsel/policy.js | 백엔드 없음 | 더미 |
| FAQ | `pages/FAQ.jsx` | counsel/FAQ.js | 백엔드 없음 | 더미 |
| Policy (약관 목록) | `pages/Policy.jsx` | counsel/policy.js | 백엔드 없음 | 더미 |
| PolicyDetail | `pages/PolicyDetail.jsx` | counsel/policy.js | 백엔드 없음 | 더미 |
| PayHistory / PayDetail | 컴포넌트 | contracts/pay.js | `GET /api/v1/payments`, `GET /api/v1/payments/{id}` | 더미 |

---

## 화면별 상세

### Home
- **프론트**: `Home.jsx` — 배너(계약), 공지, 최근 결제, 혜택
- **API 모듈**: `contracts/contracts.js`, `contracts/pay.js`, `ad/notification.js`
- **백엔드 매핑**:
  - 계약 목록: `GET /api/v1/contracts`
  - 최근 결제: `GET /api/v1/payments` (page=0, size=5 등)
  - 공지/혜택/이벤트: Backend에 ad 전용 API 없음 → 별도 협의 필요

### Auth (로그인)
- **프론트**: `auth/Auth.jsx`
- **API 모듈**: `user/login.js`
- **백엔드**: `GET /api/v1/auth/oauth/authorize-url/{provider}` (kakao | naver) — **연동 완료**

### SignUp (회원가입)
- **프론트**: `auth/SignUp.jsx`
- **API 모듈**: `user/phone.js`, `user/signup.js`
- **백엔드 매핑**:
  - 인증 발송: `POST /api/v1/auth/sms/send` (body: `phone`)
  - 인증 확인: `POST /api/v1/auth/sms/verify` (body: `phone`, `code`)
  - 회원가입: `POST /api/v1/auth/signup` (body: Backend SignupRequest 스펙 확인)

### My / MyDetail
- **프론트**: `My.jsx`, `MyDetail.jsx`
- **API 모듈**: `user/info.js` — getUserInfo, getUserDetail
- **백엔드**: `GET /api/v1/users/me` (한 번에 조회 가능하면 상세도 동일 엔드포인트)

### Invite (초대)
- **프론트**: `Invite.jsx`
- **API 모듈**: `user/invite.js` — getInvite
- **백엔드**: `GET /api/v1/users/me/referral`

### Benefit / Point
- **프론트**: `Benefit.jsx`, `Point.jsx` 및 포인트 내역 컴포넌트
- **API 모듈**: `user/point.js` — getPoints, getPointHistory, getCoupons 등
- **백엔드**: `GET /api/v1/points`, `GET /api/v1/coupons`

### Coupon
- **프론트**: `Coupon.jsx`
- **API 모듈**: `user/coupon.js`, `user/fee.js` — applyCoupon, cancelCoupon, getUserFee
- **백엔드**: `POST /api/v1/coupons/use`, `POST /api/v1/coupons/validate` 등 (apply/cancel은 Backend 스펙에 맞게 매핑), 수수료는 Backend 확인

### Alarm / AlarmSetting
- **프론트**: `Alarm.jsx`, `AlarmSetting.jsx`
- **API 모듈**: `user/alarm.js` — getAlarms, readAlarm, getAlarmSettings, updateAlarmSetting
- **백엔드 매핑**:
  - 알림 목록/읽음: `GET /api/v1/notifications`, `PATCH /api/v1/notifications/{id}/read`, `PATCH /api/v1/notifications/read-all`
  - 알림 설정: `GET /api/v1/users/me/notification-settings`, `PATCH /api/v1/users/me/notification-settings`

### Counsel / FAQ / Policy / PolicyDetail
- **프론트**: `Counsel.jsx`, `FAQ.jsx`, `Policy.jsx`, `PolicyDetail.jsx`
- **API 모듈**: `counsel/FAQ.js`, `counsel/policy.js`
- **백엔드**: FAQ·약관 전용 API 없음 — Backend 추가 개발 또는 CMS 연동 필요

### 결제 내역 / 상세
- **프론트**: `PayHistoryContent.jsx`, `ContentPayDetail.jsx` 등
- **API 모듈**: `contracts/pay.js` — getPaymentHistoryRecent, getPaymentHistoryAll, getPaymentDetail
- **백엔드**: `GET /api/v1/payments`, `GET /api/v1/payments/{id}`, `GET /api/v1/payments/{id}/receipt`

---

## 상태 범례

| 상태 | 설명 |
|------|------|
| ✅ 연동됨 | 프론트에서 실제 백엔드 호출 중 |
| 더미 | 프론트는 더미 반환, 백엔드 연동 전 |
| 일부 연동 | 일부만 백엔드 호출, 나머지 더미 또는 미구현 |
| 백엔드 없음 | 해당 기능의 Backend API 미구현 |

---

## 백엔드 엔드포인트 빠른 참조 (연동 시)

```
# 인증
GET  /api/v1/auth/oauth/authorize-url/{provider}
POST /api/v1/auth/sms/send
POST /api/v1/auth/sms/verify
POST /api/v1/auth/signup
POST /api/v1/auth/login
POST /api/v1/auth/refresh
POST /api/v1/auth/logout

# 사용자
GET   /api/v1/users/me
PATCH /api/v1/users/me
GET   /api/v1/users/me/notification-settings
PATCH /api/v1/users/me/notification-settings
GET   /api/v1/users/me/referral

# 계약
GET    /api/v1/contracts
POST   /api/v1/contracts
GET    /api/v1/contracts/{id}
PATCH  /api/v1/contracts/{id}
DELETE /api/v1/contracts/{id}

# 결제
GET  /api/v1/payments
GET  /api/v1/payments/{id}
GET  /api/v1/payments/{id}/receipt
POST /api/v1/payments/prepare
POST /api/v1/payments/success
POST /api/v1/payments/fail

# 포인트 / 쿠폰 / 알림
GET   /api/v1/points
POST  /api/v1/points/use
GET   /api/v1/coupons
GET   /api/v1/coupons/{id}
POST  /api/v1/coupons/validate
POST  /api/v1/coupons/use
GET   /api/v1/notifications
PATCH /api/v1/notifications/read-all
PATCH /api/v1/notifications/{id}/read
```

---

*문서 갱신: 새 화면/API 추가 시 이 맵을 함께 업데이트하면 프론트·백·피그마 매핑 추적이 쉬워집니다.*
