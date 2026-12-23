-- DOC-01 정책 서류 목록 자동 채우기 (MySQL)

-- 정책의 서류 목록(policy_documents)을 누가 만들었는지. 목록이 비어 있어도 남으므로, 운영자가 일부러 비운 목록도 자동으로 다시 채우지 않는다.
--   AUTO     수집한 원문(policies.documents_text)에서 자동으로 나눈 목록. 원문이나 나누는 규칙이 바뀌면 다시 만든다
--   OPERATOR 운영자가 저장한 목록(API-088). 자동으로 바꾸지 않는다
CREATE TABLE policy_document_lists (
    policy_id BIGINT      NOT NULL,
    origin    VARCHAR(20) NOT NULL,
    PRIMARY KEY (policy_id),
    CONSTRAINT fk_policy_document_lists_policy FOREIGN KEY (policy_id) REFERENCES policies (id) ON DELETE CASCADE
);

-- 지금까지 저장된 목록은 모두 운영자가 만든 것이다.
INSERT INTO policy_document_lists (policy_id, origin) SELECT DISTINCT policy_id, 'OPERATOR' FROM policy_documents;

-- 원문에는 있지만 마스터에 없는 서류(신청서, 동의서, 임신확인서 등)를 원문 문구 그대로 모아 두는 항목.
-- 임신확인서·소견서도 이 항목으로 올릴 수 있어 건강 정보 서류로 둔다(민감정보 처리 동의가 있어야 올릴 수 있다).
INSERT INTO document_masters (name, issuer, issue_url, health_related) VALUES ('그 밖의 서류', NULL, NULL, TRUE);
