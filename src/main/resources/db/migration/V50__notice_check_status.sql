-- 판정 상태 '추가 정보 확인 필요'(NEEDS_INFO)에서 회원이 더 답할 것이 없고 공고를 읽어야만 아는 정책을 '공고 확인 필요'(NOTICE_CHECK)로 나눈다 (ELG-02)
-- 상태 열은 글자(VARCHAR)라 구조는 그대로이고, 이미 저장한 판정만 새 기준으로 옮긴다. 그래야 다음 재판정(매일 새벽)을 기다리지 않고 화면이 바뀐다.

-- 날짜 없이 '마감'이라고만 적힌 정책은 신청이 끝난 것이다(Policy.isClosedWithoutDate와 같은 기준).
-- 여기서 옮기지 않으면 재판정 때 회원마다 100건쯤이 '최근 판정이 바뀐 정책'에 쌓여 진짜 변화가 밀려난다.
UPDATE user_policy_match SET status = 'CLOSED'
 WHERE status = 'NEEDS_INFO'
   AND policy_id IN (SELECT id FROM policies
                      WHERE apply_always_open = FALSE AND apply_start_at IS NULL AND apply_end_at IS NULL
                        AND REPLACE(apply_period_text, ' ', '') IN ('마감', '신청마감', '접수마감', '모집마감'));

-- missing_fields: 회원이 더 알려주면 판단할 수 있는 항목. 없으면 NULL
UPDATE user_policy_match SET status = 'NOTICE_CHECK' WHERE status = 'NEEDS_INFO' AND missing_fields IS NULL;
