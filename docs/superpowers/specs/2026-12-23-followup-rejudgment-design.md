# 설계: 판정 보완 질문 + 재판정 (API-020/021, ONB-04)

- 날짜: 2026-12-23
- 담당: 박정혁
- 상태: 승인(사용자가 "전 ② 보완 질문+재판정" 진행 지시)

## 의도 / 왜

[FollowUpServiceStub](../../../src/main/java/com/example/benefit/followup/FollowUpServiceStub.java)가
빈 목록·자리표시자 jobId만 주는 스텁이다. 판정에서 UNKNOWN이 된 조건을 회원이 보완 입력하면
해당 조건을 다시 평가(재판정)하도록 실제 구현한다. 재판정 파이프라인
(`EligibilityJobService.start` → `EligibilityJobRequestedEvent` → `@Async` `EligibilityJobRunner`)과
프로필 저장(`OnboardingStore`)·판정 읽기(`OnboardingMemberProfileReader`)는 이미 있으므로 재사용한다.

## 목표

- API-020 `list`: 회원의 판정 결과(`user_policy_match`) 중 `NEEDS_INFO` 매치가 남긴
  `missingFields`(빠진 프로필 필드)에서 보완 질문을 만든다.
- API-021 `answer`: 답변(모름/응답 안 함 포함)을 저장하고, 실제 값은 프로필에 되써서 재판정을 건다.
  여러 질문에 연달아 답하면 재판정은 **한 번으로 합쳐진다**(기존 `start`의 활성 작업 재사용).
- 30일 내에 답(모름 포함)한 질문은 목록에서 **제외**한다(ONB-04 재질문 억제).

## 비목표 / 안티목표

- **질문 문구 카탈로그 정식화**: 온보딩 질문도 BASIC 외에는 미확정(코드 placeholder)이다.
  구조화 필드(생년월·지역·가구원 수·소득·학자금 구간)만 최소 문구를 두고, 나머지는 일반 폴백.
  풍부한 문구/선택지는 온보딩 카탈로그 확정 시 후속.
- 판정 엔진·프로필 저장 구조 변경 — 그대로 둔다(답변은 프로필 key로 되쓰기만).
- 재판정 완료를 동기로 기다리기 — 비동기 그대로(202), 결과는 jobId로 조회.

## 결정 (내 판단, 사용자 위임한 how)

1. **질문 생성원 = `PolicyMatch.missingFields`.** 판정이 UNKNOWN 조건마다 보완 입력 필드를
   이미 기록한다(쉼표 구분). 저장된 근거(reasonsJson)에는 필드 key가 없어, 필드 기준으로
   카탈로그에서 질문을 만든다.
2. **답변 저장 = 새 테이블 `member_followup_answers`(member_id, field, resolution, answered_at,
   UNIQUE(member_id, field)).** resolution = ANSWERED / UNKNOWN / DECLINED. 30일 재질문 제외와
   "모름도 다시 안 물음"을 이 timestamp로 판단. 민감 값 자체는 여기 저장하지 않는다(프로필로).
3. **실제 값 되쓰기 = `OnboardingStore`(암호화 저장)의 해당 필드 key.** `OnboardingMemberProfileReader`가
   단계 구분 없이 key로 평탄화해 읽으므로, 보완 답변을 `OTHER` 단계에 머지 저장하면 재판정이 반영한다.
   단계 머지를 위해 `OnboardingStore.putAnswer(memberId, step, key, value)` 추가(기존 saveStep은 단계 전체 교체).
   모름/응답 안 함은 프로필에 쓰지 않는다(값이 없으므로). 기록 테이블에만 남겨 30일 제외.
4. **재판정 = `EligibilityJobService.start(memberId, "FOLLOW_UP_ANSWER")`.** 활성(대기·실행) 작업이
   있으면 그대로 돌려줘 **합쳐진다**. 반환 jobId를 응답에 싣는다.
5. **questionId = `flup_<field>`.** answer가 역으로 field를 복원.

## 흐름

- `list(memberId)`:
  1. `matchRepository.findByMemberId` → status == NEEDS_INFO 매치.
  2. 각 매치의 `missingFields` 분해 → 필드별 대표 policyId(첫 매치) 수집(distinct).
  3. 최근 30일 내 답(resolution 무관)한 필드 제외.
  4. 남은 필드마다 `FollowUpQuestionCatalog`로 질문 생성(askedAt = now).
- `answer(memberId, questionId, value)`:
  1. field = questionId에서 복원.
  2. resolution 판정: value가 "UNKNOWN"/"DECLINED" 마커면 그 값, 아니면 ANSWERED.
  3. `member_followup_answers` upsert(answered_at = now).
  4. ANSWERED면 `OnboardingStore.putAnswer(memberId, OTHER, field, value)`.
  5. `EligibilityJobService.start` → jobId. `FollowUpAnswerResponse(questionId, jobId)` (202).

## 파일

신규:
- `db/migration/V40__followup_answers.sql` (번호 = 현재 마지막 V39 + 1)
- `followup/MemberFollowUpAnswer.java`(엔티티), `MemberFollowUpAnswerRepository.java`
- `followup/FollowUpQuestionCatalog.java`
- `followup/FollowUpServiceImpl.java`
- `src/test/java/.../followup/FollowUpServiceTest.java`

변경:
- `followup/FollowUpServiceStub.java` 삭제
- `onboarding/OnboardingStore.java` — `putAnswer` 추가

## 테스트 (TDD)

- NEEDS_INFO 매치의 missingFields로 질문 생성, 필드 distinct·대표 policyId.
- NEEDS_INFO 아닌 매치·missingFields 없는 매치는 질문 안 만듦.
- 30일 내 답한 필드 제외, 31일 전 답한 필드는 다시 나옴.
- answer(ANSWERED): member_followup_answers 기록 + 프로필(OnboardingStore)에 값 반영.
- answer(UNKNOWN): 기록은 되지만 프로필엔 안 씀, 그래도 30일 제외됨.
- 연속 answer 2건 → 활성 EligibilityJob 1개(합쳐짐).
