-- 받은 지원을 검색해 고르기만 해도 저장한다. 금액을 모르거나 적지 않았으면 비워 둔다(0원과 구분한다).
ALTER TABLE received_benefits MODIFY COLUMN amount BIGINT NULL;
