-- ELG-01 판정 작업이 어느 시점의 입력으로 판정했는지 남기고, 판정 근거 칸을 넓힌다 (API-028·029) (MySQL)
-- 판정을 시작할 때 상황 입력 답과 민감정보 동의가 마지막으로 바뀐 시각. 그 뒤로 입력이 바뀌었으면 요약을 볼 때 다시 판정한다.
ALTER TABLE eligibility_jobs ADD COLUMN input_changed_at DATETIME(6);

-- 근거에는 소득 비율처럼 회원 상황을 알 수 있는 값이 있어 암호화해 저장한다. 암호문은 평문보다 길어서 칸을 넓힌다.
ALTER TABLE user_policy_match MODIFY COLUMN reasons_json MEDIUMTEXT NOT NULL;
-- 전에 평문으로 저장한 근거는 지운다. 판정 상태는 그대로 두고, 근거는 다음 판정(매일 갱신·요약 조회) 때 암호화해 다시 채운다.
UPDATE user_policy_match SET reasons_json = '[]';
