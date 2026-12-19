-- 비교(CMP-01)·AI 설명(AI-01~03)·용어 풀이(AI-02)에 필요한 정책 원문 필드. 수집(DAT-01) 정규화본이 채운다.
ALTER TABLE policies ADD COLUMN policy_type VARCHAR(20);
ALTER TABLE policies ADD COLUMN target_text VARCHAR(2000);
ALTER TABLE policies ADD COLUMN selection_criteria VARCHAR(2000);
ALTER TABLE policies ADD COLUMN support_content VARCHAR(2000);
ALTER TABLE policies ADD COLUMN amount_text VARCHAR(300);
-- 구조화한 금액(원). '실비 지원'처럼 금액이 없으면 NULL
ALTER TABLE policies ADD COLUMN amount_value BIGINT;
ALTER TABLE policies ADD COLUMN amount_cycle VARCHAR(20);
-- 정액이면 TRUE, '최대 OO원'이면 FALSE(금액 비교 문장을 만들지 않는다)
ALTER TABLE policies ADD COLUMN amount_exact BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE policies ADD COLUMN support_period_text VARCHAR(300);

-- AI-02 용어 사전. policy_id가 있으면 그 정책에서만 쓰는 덮어쓰기 풀이. 검수 전(reviewed=FALSE)은 노출하지 않는다.
CREATE TABLE glossary_terms (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    term        VARCHAR(100)  NOT NULL,
    definition  VARCHAR(1000) NOT NULL,
    source_name VARCHAR(200)  NOT NULL,
    source_url  VARCHAR(1000),
    policy_id   BIGINT,
    reviewed    BOOLEAN       NOT NULL DEFAULT FALSE,
    PRIMARY KEY (id),
    CONSTRAINT fk_glossary_terms_policy FOREIGN KEY (policy_id) REFERENCES policies (id)
);

-- AI-01 정책별 AI 설명(개인정보 없이 정책 단위로 생성·캐시). 원문 해시가 바뀌면 다시 만든다.
CREATE TABLE policy_ai_summaries (
    policy_id      BIGINT        NOT NULL,
    source_hash    CHAR(64)      NOT NULL,
    status         VARCHAR(30)   NOT NULL,
    content_json   TEXT,
    failure_detail VARCHAR(1000),
    generated_at   DATETIME(6),
    updated_at     DATETIME(6)   NOT NULL,
    PRIMARY KEY (policy_id),
    CONSTRAINT fk_policy_ai_summaries_policy FOREIGN KEY (policy_id) REFERENCES policies (id)
);

-- AI-03 회원별 생활 예시 캐시(24시간). 입력(정책 원문 + 일반화한 속성)이 바뀌면 다시 만든다.
CREATE TABLE ai_example_cache (
    member_id    BIGINT      NOT NULL,
    policy_id    BIGINT      NOT NULL,
    input_hash   CHAR(64)    NOT NULL,
    content_json TEXT        NOT NULL,
    cached_until DATETIME(6) NOT NULL,
    PRIMARY KEY (member_id, policy_id),
    CONSTRAINT fk_ai_example_cache_policy FOREIGN KEY (policy_id) REFERENCES policies (id)
);
