-- APL-01 신청 단계를 제목과 보조 설명으로 나눠 보여준다 (API-041·089) (MySQL)
-- 기존 content는 단계 제목으로 쓰고, 보조 설명("1.7(목) 18:00까지")은 새 열에 둔다. 기존 단계는 설명 없이 그대로 보인다.
ALTER TABLE policy_application_steps ADD COLUMN description VARCHAR(500);
