-- AI-01~03 AI 설명·용어 풀이·생활 예시. 정책 원문 필드(policy_type 등)는 V24__policies가 만든다 (API-038~040) (MySQL)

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
