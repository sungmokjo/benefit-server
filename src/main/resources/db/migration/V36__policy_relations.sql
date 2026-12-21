-- CMP-01·DUP-01·02 혜택 비교·중복 수혜 분석에 쓰는 정책 간 관계 (API-057·058) (MySQL)
-- DUP-02 정책 간 중복 수혜 관계(운영자 등록). 쌍은 작은 ID를 policy_a_id에 둔다.
CREATE TABLE policy_relations (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    policy_a_id      BIGINT        NOT NULL,
    policy_b_id      BIGINT        NOT NULL,
    relation_type    VARCHAR(30)   NOT NULL,
    relation_status  VARCHAR(30)   NOT NULL,
    message          VARCHAR(300),
    condition_text   VARCHAR(500),
    evidence_excerpt VARCHAR(1000),
    evidence_url     VARCHAR(1000),
    evidence_date    DATE,
    PRIMARY KEY (id),
    CONSTRAINT uk_policy_relations_pair UNIQUE (policy_a_id, policy_b_id),
    CONSTRAINT fk_policy_relations_a FOREIGN KEY (policy_a_id) REFERENCES policies (id),
    CONSTRAINT fk_policy_relations_b FOREIGN KEY (policy_b_id) REFERENCES policies (id)
);
