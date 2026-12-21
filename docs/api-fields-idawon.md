# API 요청·응답 필드 (담당: 이다원)

인증 · 회원 탈퇴 · 서비스 공통 · 관심·알림 중 **구현 완료된 API**의 실제 필드입니다. 코드 기준이며, 명세와 다르면 이 문서가 맞습니다.

## 0. 공통

- Base URL: `/api/v1`
- 회원 API: `Authorization: Bearer {accessToken}` 헤더 필수
- Refresh 토큰: `refresh_token` 쿠키(HttpOnly, Path=/api/v1/auth)로만 오가며 본문에는 없음 → 요청 시 `credentials: 'include'`
- 일시: `2026-12-21T10:30:00+09:00` (초 단위), 날짜: `2026-12-21`
- 값이 없으면 `null` (단, 표시한 일부 응답은 필드 자체를 생략)

**성공**
```json
{ "data": { ... } }
{ "data": [ ... ], "meta": { "page": 0, "size": 20, "totalElements": 12, "totalPages": 1 } }
```

**실패**
```json
{
  "error": {
    "code": "INVALID_INPUT",
    "message": "입력값을 다시 확인해 주세요",
    "fieldErrors": [ { "field": "birthYearMonth", "reason": "FORMAT", "message": "YYYY-MM 형식으로 입력해 주세요" } ]
  },
  "traceId": "3f9a1c2b7d10"
}
```
`message`는 화면에 그대로 보여줘도 되는 문구, `fieldErrors`는 없으면 생략.

| code | HTTP | 언제 |
|---|---|---|
| INVALID_INPUT | 400 | 입력값 형식·범위 오류, 잘못된 JSON·enum 값 |
| UNAUTHORIZED | 401 | 토큰 없음·잘못됨, Refresh 쿠키 없음·만료·재사용 |
| TOKEN_EXPIRED | 401 | Access 토큰 만료 → `POST /auth/token/refresh` 후 재요청 |
| REAUTH_REQUIRED | 401 | 재인증 토큰 없음·만료, 가입 토큰(signupToken) 만료 |
| REAUTH_FAILED | 401 | 재인증 시 로그인한 계정과 다른 소셜 계정 |
| FORBIDDEN | 403 | 권한 없음(운영 API를 일반 회원이 호출 등) |
| UNDER_AGE_14 | 403 | 만 14세 미만 가입 |
| NOTIFICATION_CONSENT_REQUIRED | 403 | 알림 수신 미동의 상태에서 푸시 켬 |
| NOT_FOUND | 404 | 대상 없음 |
| ALREADY_SIGNED_UP | 409 | 이미 가입된 소셜 계정으로 가입 완료 시도 |
| LEGAL_DOCUMENT_VERSION_EXISTS | 409 | (운영) 같은 약관 버전 재등록 |
| EXTERNAL_API_FAILED | 503 | 카카오·네이버 서버 호출 실패 |
| INTERNAL_ERROR | 500 | 서버 오류 |

---

## 1. 인증 (카카오·네이버 소셜 로그인만)

### API-005 소셜 로그인 `POST /auth/social/{provider}` · 공개
`provider`: `kakao` / `naver`

요청
| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| authorizationCode | string | Y | 소셜 인가 코드 |
| redirectUri | string | Y | 인가 요청 때 쓴 redirect URI (콘솔 등록값과 같아야 함) |
| state | string | N | 네이버는 필수, 카카오는 생략 가능 |

응답 200 — **기존 회원** (Refresh 쿠키도 같이 내려감)
```json
{ "data": { "accessToken": "eyJ...", "tokenType": "Bearer", "expiresIn": 900,
            "signupRequired": false, "onboardingStatus": "CONSENT_REQUIRED",
            "reconsentRequired": false, "role": "USER" } }
```
응답 200 — **신규 회원** (쿠키 없음, 아래 006으로 가입 완료)
```json
{ "data": { "signupRequired": true, "signupToken": "eyJ...", "emailProvided": false } }
```
- 두 경우 모두 없는 필드는 **생략**됩니다.
- `onboardingStatus`: `CONSENT_REQUIRED`(S02) / `IN_PROGRESS`(S03) / `COMPLETED`(S05) — 현재는 동의 연동 전이라 항상 `CONSENT_REQUIRED`
- `role`: `USER` / `ADMIN`
- `emailProvided`: 소셜이 이메일을 줬는지. false면 006에서 이메일을 선택 입력받을 수 있음

### API-006 소셜 회원가입 완료 `POST /auth/social/signup` · 공개
요청
| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| signupToken | string | Y | 005의 signupToken (10분) |
| birthYearMonth | string | Y | `YYYY-MM`, 만 14세 미만이면 403 UNDER_AGE_14 |
| email | string | N | 소셜이 이메일을 주지 않은 경우만 |

응답 201 (Refresh 쿠키)
```json
{ "data": { "accessToken": "eyJ...", "tokenType": "Bearer", "expiresIn": 900,
            "userId": 1001, "onboardingStatus": "CONSENT_REQUIRED" } }
```

### API-007 토큰 재발급 `POST /auth/token/refresh` · 공개(Refresh 쿠키)
요청: 본문 없음 (쿠키 자동 전송)
응답 200 (새 Refresh 쿠키, 쓸 때마다 교체)
```json
{ "data": { "accessToken": "eyJ...", "tokenType": "Bearer", "expiresIn": 900 } }
```

### API-008 로그아웃 `POST /auth/logout` · 회원
| 헤더 | 필수 | 설명 |
|---|---|---|
| X-Push-Token | N | 앱이면 이 기기의 푸시 토큰 → 함께 삭제 |

응답 204 (Refresh 쿠키 삭제)

### API-009 재인증 `POST /auth/reauthenticate` · 회원
탈퇴 전에 가입한 소셜로 한 번 더 로그인해서 받은 인가 코드를 보냅니다.

| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| authorizationCode | string | Y | 소셜 인가 코드 |
| redirectUri | string | Y | |
| state | string | N | 네이버만 |

응답 200
```json
{ "data": { "reauthToken": "eyJ...", "expiresIn": 300 } }
```

### API-112 계정 정보 조회 `GET /me/account` · 회원
```json
{ "data": { "userId": 1001, "provider": "KAKAO", "email": "a@example.com", "name": "다원",
            "role": "USER", "createdAt": "2026-12-21T09:30:00+09:00" } }
```
`email`, `name`은 없으면 null.

---

## 2. 회원 탈퇴

### API-026 회원 탈퇴 `DELETE /me` · 회원
| 헤더 | 필수 | 설명 |
|---|---|---|
| X-Reauth-Token | Y | 009의 reauthToken (5분) |

응답 204 (Refresh 쿠키 삭제). 흐름: 소셜 로그인 창 → 009 → 026

---

## 3. 서비스 공통

### API-120 공지 목록 `GET /notices?page=0&size=20` · 공개
고정 공지 먼저, 최신순. `meta` 포함.
```json
{ "data": [ { "noticeId": 1, "title": "서비스 오픈 안내", "pinned": true,
              "publishedAt": "2026-12-21T09:00:00+09:00" } ],
  "meta": { "page": 0, "size": 20, "totalElements": 1, "totalPages": 1 } }
```

### API-121 공지 상세 `GET /notices/{noticeId}` · 공개
```json
{ "data": { "noticeId": 1, "title": "...", "content": "...", "pinned": true,
            "publishedAt": "...", "updatedAt": "..." } }
```

### API-122 배너 `GET /banners` · 공개
```json
{ "data": [ { "bannerId": 1, "title": "...", "imageUrl": "https://...", "linkUrl": null } ] }
```
노출 순서대로. `linkUrl`이 null이면 누를 수 없는 배너.

### API-123 FAQ `GET /faqs?category=` · 공개
`category`(생략 시 전체): `ACCOUNT` / `BENEFIT` / `JUDGMENT` / `APPLICATION` / `PRIVACY` / `ETC`
```json
{ "data": [ { "faqId": 1, "category": "JUDGMENT", "categoryLabel": "자격 판정",
              "question": "...", "answer": "..." } ] }
```

### API-124 1:1 문의 등록 `POST /me/inquiries` · 회원
| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| category | string | Y | `ACCOUNT` / `BENEFIT` / `JUDGMENT` / `APPLICATION` / `BUG` / `ETC` |
| title | string | Y | 최대 100자 |
| content | string | Y | 최대 2000자 |

응답 201 — 아래 문의 객체

### API-125 내 문의 내역 `GET /me/inquiries?page=0&size=20` · 회원
```json
{ "data": [ { "inquiryId": 7, "category": "BUG", "categoryLabel": "오류·불편",
              "title": "...", "content": "...", "status": "RECEIVED",
              "answer": null, "answeredAt": null, "createdAt": "..." } ],
  "meta": { ... } }
```
`status`: `RECEIVED`(접수) / `ANSWERED`(답변 완료)

### API-126 약관·정책 문서 `GET /legal-documents/{type}?version=` · 공개
`type`: `terms` / `privacy-policy` / `privacy-required` / `sensitive` / `notification` / `document-upload` (대문자·언더스코어도 가능)
`version` 생략 시 현재 시행 버전.
```json
{ "data": { "type": "TERMS", "version": "2026-12-01", "title": "서비스 이용약관",
            "content": "...", "effectiveFrom": "2026-12-01", "current": true } }
```

### API-127 문서 버전 목록 `GET /legal-documents/{type}/versions` · 공개
```json
{ "data": [ { "version": "2027-01-01", "title": "...", "effectiveFrom": "2027-01-01", "current": false, "upcoming": true },
            { "version": "2026-12-01", "title": "...", "effectiveFrom": "2026-12-01", "current": true, "upcoming": false } ] }
```

---

## 4. 알림 (앱 푸시만, 이메일 없음)

### API-052 알림 설정 조회 `GET /me/notification-settings` · 회원
```json
{ "data": {
    "channels": { "push": true },
    "quietHours": { "enabled": true, "start": "21:00", "end": "08:00" },
    "deadlineAlerts": { "enabled": true, "offsets": [7, 3, 1] },
    "documentReminder": true,
    "newPolicyDigest": "DAILY",
    "categories": { "applicationSchedule": true, "extraDeadline": true, "newMatch": true,
                    "policyChanged": true, "inquiryAnswered": true },
    "notificationConsent": true } }
```
저장한 적 없으면 위 기본값. `categories`는 화면 알림 분류 5개별 켜기·끄기 (아래 매핑표). 끈 분류는 알림함에도 쌓이지 않음. `newPolicyDigest`: `INSTANT` / `DAILY` / `WEEKLY` / `OFF`

### API-053 알림 설정 변경 `PUT /me/notification-settings` · 회원
통째로 저장. 모든 필드 필수(`notificationConsent` 제외).
```json
{ "channels": { "push": true },
  "quietHours": { "enabled": true, "start": "21:00", "end": "08:00" },
  "deadlineAlerts": { "enabled": true, "offsets": [7, 3, 1] },
  "documentReminder": true,
  "newPolicyDigest": "WEEKLY",
  "categories": { "applicationSchedule": true, "extraDeadline": true, "newMatch": true,
                  "policyChanged": false, "inquiryAnswered": true } }
```
- `categories` 5개 모두 필수
- `offsets`: 7·3·1 중에서만, 알림 켰으면 1개 이상
- 시각은 `HH:mm`, 시작=끝이면 400
- 응답 200: 052와 같은 구조

### API-054 알림함 `GET /me/notifications?type=&unreadOnly=false&page=0&size=20` · 회원
```json
{ "data": { "unreadCount": 2,
            "items": [ { "notificationId": 9031, "type": "DEADLINE", "category": "APPLICATION_SCHEDULE", "title": "...", "body": "...",
                         "policyId": 3107, "createdAt": "...", "readAt": null, "delivery": "SENT" } ] },
  "meta": { ... } }
```
- `type`: 아래 알림 종류(세분화), `category`: 화면 분류(서버가 type에서 계산 → 프론트 매핑 불필요)
- `policyId`: 묶음 알림·문의 답변이면 null
- `delivery`: `SENT` / `FAILED_INBOX_ONLY`(발송 실패, 알림함에만)

### API-055 읽음 처리 `PATCH /me/notifications/read` · 회원
```json
{ "notificationIds": [9031, 9017], "all": false }
```
`all: true`면 전체. 둘 다 없으면 400.
```json
{ "data": { "updated": 2, "unreadCount": 0 } }
```

### API-056 푸시 기기 등록 `POST /me/push-devices` · 회원
| 필드 | 타입 | 필수 | 설명 |
|---|---|---|---|
| platform | string | Y | `ANDROID` / `IOS` / `WEB` |
| pushToken | string | Y | 최대 512자 |
| appVersion | string | N | |

응답 201 `{ "data": { "deviceId": 318 } }` — 같은 토큰을 다시 보내면 갱신(같은 deviceId)

### 알림 분류(category) ↔ 알림 종류(type)
| 화면 분류 `category` | 설정 필드 `categories.*` | 서버 `type` |
|---|---|---|
| APPLICATION_SCHEDULE (신청 일정) | applicationSchedule | APPLY_START, DEADLINE, RESULT_ANNOUNCEMENT, REAPPLY |
| EXTRA_DEADLINE (정책별 추가 마감) | extraDeadline | EXTRA_DEADLINE, DOCUMENT_REMINDER |
| NEW_MATCH (새 맞춤 정책) | newMatch | NEW_MATCH |
| POLICY_CHANGED (정책 내용 변경) | policyChanged | POLICY_CHANGED |
| INQUIRY_ANSWERED (문의 답변) | inquiryAnswered | INQUIRY_ANSWERED |

type 의미: APPLY_START 신청 시작 / DEADLINE 마감 D-7·3·1 / EXTRA_DEADLINE 정책별 추가 마감(예: 가구원 동의 마감) / DOCUMENT_REMINDER 서류 준비(체크리스트 미완료 + 마감 D-5) / NEW_MATCH 신규 맞춤 정책 / POLICY_CHANGED 관심 정책 내용 변경 / RESULT_ANNOUNCEMENT 결과 발표 / REAPPLY 재모집 / INQUIRY_ANSWERED 1:1 문의 답변

---

## 5. 운영자 전용 (role = ADMIN)

| 메서드 | 엔드포인트 | 설명 |
|---|---|---|
| POST | /admin/legal-documents | 약관 새 버전 등록 `{ type, version, title, content, effectiveFrom }` |
| GET | /admin/inquiries?status=&page=&size= | 문의 목록 (`RECEIVED` / `ANSWERED`) |
| PUT | /admin/inquiries/{inquiryId}/answer | 문의 답변 `{ "answer": "..." }` → 첫 답변이면 회원 알림함에 INQUIRY_ANSWERED |

---

## 아직 없는 API
- 관심 정책 048~050, 신청 일정 051: 정책(Policy) 데이터 머지 후
- 개인정보 열람·내보내기·항목 삭제 022~025: 상황 입력 저장 구현 후
- 이메일 수신 거부 130: 이메일 알림을 쓰지 않아 제외
