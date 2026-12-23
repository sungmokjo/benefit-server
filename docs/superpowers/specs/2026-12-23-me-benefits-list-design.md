# 설계: `/me/benefits` 맞춤 혜택 목록 (API-034)

- 날짜: 2026-12-23
- 담당: 박정혁
- 상태: 승인(대화에서 포함/정렬 기준 확정)

## 의도 / 왜

`GET /api/v1/me/benefits`(API-034)는 현재 `BenefitService`가 스텁이라 빈
리스트·count 0만 반환한다. 회원 판정 결과(`user_policy_match`)를 바탕으로 한
"내 맞춤 혜택" 목록을 실제로 채운다. 판정 요약(API-028)은 이미 같은 테이블을
읽고 있으므로, 목록 화면도 같은 데이터로 카드를 조립한다.

## 목표

- 회원의 판정 결과에서 맞춤 정책 카드 목록을 상태·마감 기준으로 정렬해 반환.
- 페이지네이션(`page`, `size`, 최대 50)은 기존 컨트롤러 계약 그대로 유지.
- `count(memberId)`는 목록에 노출되는(= 제외 대상이 아닌) 정책 수를 반환.

## 비목표 / 안티목표

- `status` / `category` / `sort` 쿼리 파라미터 추가 — 이번 범위 아님.
  (`category`는 정책 분야 컬럼 DAT-02 선행 필요, 지금은 항상 null.)
- 판정 엔진·보완 질문·재판정 — 별도 작업(②).
- 판정 결과가 없는 회원에 대한 첫 판정 트리거 — 요약 API가 담당, 여기선 안 함.

## 포함 / 정렬 기준 (확정)

- **제외:** `NOT_ELIGIBLE`(대상 아님), status가 null인 매치.
- **포함:** 그 외 전부 — `CLOSED`(마감)도 포함하되 뒤쪽.
- **정렬:** 상태 표시 순서
  `LIKELY → DUPLICATE_CHECK → NEEDS_INFO → PARTIAL → UPCOMING → CLOSED → NOT_JUDGED`
  (요약 서비스 `COUNTED`와 동일), 같은 상태 안에서는 마감 임박순
  (마감 전은 빠른 순, 마감일 없음/상시는 중간, 마감 지남은 최근순 — 기존
  `FavoriteServiceImpl`의 `deadlineGroup`/`deadlineKey`와 동일 규칙).

## 제약

- KST 기준 시각(`KstTime`/`Clock`)으로 dDay·마감 판단.
- `dDay`: 상시·마감일 없음·마감 지남이면 null (기존 `PolicyService`와 동일).
- 근거 문장·상태 라벨은 기존 `MatchSummaries` 로직을 그대로 재사용.

## 접근 (고려한 방법)

1. **기존 컴포넌트 재사용(채택).** `PolicyMatchRepository`에 회원 단위 조회를
   추가해 매치를 읽고, `PolicyRepository.findByIdIn`으로 정책을, `MatchSummaries`로
   status/label/primaryReason을 채운다. `FavoriteServiceImpl.toItem`과 거의 같은
   카드 조립을 공유. — 중복 최소, 요약/관심목록과 동작 일관.
2. 전용 네이티브 쿼리로 조인·정렬을 DB에서 수행. — 성능은 낫지만 한 회원의 매치가
   많지 않고(요약·관심목록도 메모리 정렬), 근거 JSON 파싱이 앱에 있어 이득이 작음. 기각.

## 구현 (builder가 채울 부분 포함)

- `PolicyMatchRepository`에 `List<PolicyMatch> findByMemberId(Long memberId)` 추가.
- `BenefitService`:
  - 매치 로드 → `NOT_ELIGIBLE`·null status 제외 → 상태/마감 정렬 → 페이지 슬라이스.
  - 페이지 정책 id로 `policyRepository.findByIdIn`, `matchSummaries.of(memberId, ids)`.
  - 카드 조립: category/source = null, isFavorite = `FavoriteService.favoritePolicyIds`,
    contentChanged = false, dDay/deadlineSoon/applyPeriod = 기존 규칙.
  - `count(memberId)` = 제외 후 매치 수.
- 정렬·dDay 헬퍼는 `FavoriteServiceImpl`과 중복되므로, builder 판단으로 공용
  유틸로 추출하거나(선호) 복제 최소화. 동작은 동일해야 함.

## 테스트

- 상태별 정렬 순서(LIKELY가 먼저, CLOSED가 뒤, NOT_JUDGED 맨 뒤).
- `NOT_ELIGIBLE`·null status 제외.
- 같은 상태 내 마감 임박순.
- dDay: 마감 전 양수, 마감 지남/상시 null, deadlineSoon 경계(D-7).
- 페이지네이션 + count.
- isFavorite 반영.
