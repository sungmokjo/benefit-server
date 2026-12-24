-- 처리 정지 요청(PRF-02)을 '처리 완료'로 바꾸면 그 회원의 상황 정보를 실제로 쓰지 않는다.
-- 회원이 다시 켜면 resumed_at을 채운다. 완료했고 resumed_at이 비어 있으면 정지 중이다.
ALTER TABLE privacy_suspension_requests ADD COLUMN resumed_at TIMESTAMP(6) NULL;

-- 전에 완료로 처리한 요청도 이제부터 정지 중이므로, 그동안 상황 정보로 만들어 둔 결과를 지운다(다시 켜면 새로 판정한다).
DELETE FROM eligibility_changes WHERE member_id IN (SELECT member_id FROM privacy_suspension_requests WHERE status = 'COMPLETED');
DELETE FROM user_policy_match WHERE member_id IN (SELECT member_id FROM privacy_suspension_requests WHERE status = 'COMPLETED');
DELETE FROM eligibility_jobs WHERE member_id IN (SELECT member_id FROM privacy_suspension_requests WHERE status = 'COMPLETED');
DELETE FROM ai_example_cache WHERE member_id IN (SELECT member_id FROM privacy_suspension_requests WHERE status = 'COMPLETED');
DELETE FROM notification_dispatches WHERE dedupe_key = 'NEW_MATCH_BASELINE'
    AND member_id IN (SELECT member_id FROM privacy_suspension_requests WHERE status = 'COMPLETED');
