-- INC-02 정책별 소득·재산 기준 대조에 쓰는 정책 소득 규칙 (API-033) (MySQL)
-- INC-02 정책별 소득·재산 기준(운영자 정규화본). 원문이 어떤 소득인지 밝히지 않으면 UNSPECIFIED.
CREATE TABLE policy_income_rules (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    policy_id         BIGINT        NOT NULL,
    basis_type        VARCHAR(30)   NOT NULL,
    criterion_text    VARCHAR(500)  NOT NULL,
    -- HOUSEHOLD_MONTHLY·RECOGNIZED_INCOME: 기준중위소득 N% 이하
    max_ratio_percent DECIMAL(5, 1),
    -- KOSAF_BRACKET: 이 구간 이하(GA~MA)
    max_kosaf_bracket VARCHAR(5),
    source_excerpt    VARCHAR(1000) NOT NULL,
    source_url        VARCHAR(1000) NOT NULL,
    sort_order        INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT fk_policy_income_rules_policy FOREIGN KEY (policy_id) REFERENCES policies (id)
);
