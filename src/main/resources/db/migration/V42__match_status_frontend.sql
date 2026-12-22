-- ELG-02 판정 상태를 프론트 화면 값에 맞춘다 (API-028·029) (MySQL)
-- 대상 아님(NOT_ELIGIBLE) → 해당하지 않음(INELIGIBLE), 중복 수혜 제한 확인 필요(DUPLICATE_CHECK) → 추가 정보 확인 필요(NEEDS_INFO).
-- 검수된 조건이 없어 판정하지 않은 정책(NOT_JUDGED)은 결과를 남기지 않는다(화면의 '판정 정보 없음').
UPDATE user_policy_match SET status = 'INELIGIBLE' WHERE status = 'NOT_ELIGIBLE';
UPDATE user_policy_match SET status = 'NEEDS_INFO' WHERE status = 'DUPLICATE_CHECK';
DELETE FROM user_policy_match WHERE status = 'NOT_JUDGED';

UPDATE eligibility_changes SET from_status = 'INELIGIBLE' WHERE from_status = 'NOT_ELIGIBLE';
UPDATE eligibility_changes SET to_status = 'INELIGIBLE' WHERE to_status = 'NOT_ELIGIBLE';
UPDATE eligibility_changes SET from_status = 'NEEDS_INFO' WHERE from_status = 'DUPLICATE_CHECK';
UPDATE eligibility_changes SET to_status = 'NEEDS_INFO' WHERE to_status = 'DUPLICATE_CHECK';
DELETE FROM eligibility_changes
 WHERE from_status = 'NOT_JUDGED' OR to_status = 'NOT_JUDGED' OR from_status = to_status;
