-- 받은 지원을 검색해 고르기만 해도 저장한다. 금액을 모르거나 적지 않았으면 비워 둔다(0원과 구분한다).
ALTER TABLE received_benefits MODIFY COLUMN amount BIGINT NULL;
-- 고른 정책의 이름을 그대로 담는다. 정책 이름(policies.name)과 길이를 맞춘다.
ALTER TABLE received_benefits MODIFY COLUMN policy_name VARCHAR(300) NULL;
