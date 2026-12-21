-- SEG-01·ELG-01·02 세그먼트별 분야 우선순위와 정책 자격 규칙·판정 결과·판정 작업 (API-027~029) (MySQL)
-- SEG-01 세그먼트 → 정책 분야 우선순위(운영 설정값). 홈 섹션 순서에만 쓰고 자격 판정에는 쓰지 않는다.
CREATE TABLE segment_category_priorities (
    segment  VARCHAR(30) NOT NULL,
    category VARCHAR(30) NOT NULL,
    priority INT         NOT NULL,
    PRIMARY KEY (segment, category)
);
INSERT INTO segment_category_priorities (segment, category, priority) VALUES ('UNIVERSITY_STUDENT', 'SCHOLARSHIP_EDU', 1);
INSERT INTO segment_category_priorities (segment, category, priority) VALUES ('UNIVERSITY_STUDENT', 'HOUSING', 2);
INSERT INTO segment_category_priorities (segment, category, priority) VALUES ('JOB_SEEKER', 'EMPLOYMENT', 1);
INSERT INTO segment_category_priorities (segment, category, priority) VALUES ('EARLY_CAREER', 'ASSET', 1);
INSERT INTO segment_category_priorities (segment, category, priority) VALUES ('EARLY_CAREER', 'HOUSING', 2);
INSERT INTO segment_category_priorities (segment, category, priority) VALUES ('WORKER', 'EMPLOYMENT', 1);
INSERT INTO segment_category_priorities (segment, category, priority) VALUES ('WORKER', 'HOUSING', 2);
INSERT INTO segment_category_priorities (segment, category, priority) VALUES ('WORKER', 'LIVING', 3);
INSERT INTO segment_category_priorities (segment, category, priority) VALUES ('NEWLYWED', 'HOUSING', 1);
INSERT INTO segment_category_priorities (segment, category, priority) VALUES ('NEWLYWED', 'FAMILY', 2);
INSERT INTO segment_category_priorities (segment, category, priority) VALUES ('MIDDLE_AGED', 'EMPLOYMENT', 1);
INSERT INTO segment_category_priorities (segment, category, priority) VALUES ('MIDDLE_AGED', 'LIVING', 2);
INSERT INTO segment_category_priorities (segment, category, priority) VALUES ('YOUTH', 'EMPLOYMENT', 1);
INSERT INTO segment_category_priorities (segment, category, priority) VALUES ('YOUTH', 'HOUSING', 2);
INSERT INTO segment_category_priorities (segment, category, priority) VALUES ('YOUTH', 'ASSET', 3);
INSERT INTO segment_category_priorities (segment, category, priority) VALUES ('YOUTH', 'LIVING', 4);

-- ELG-01 정책별 자격 규칙. 승인(APPROVED)된 규칙만 판정에 쓴다.
-- 같은 group_no의 규칙은 group_logic(AND/OR)으로 묶고, 그룹끼리는 AND로 묶는다.
-- profile_field는 프로필 필드명(age는 birthYearMonth로 계산), rule_value는 쉼표로 구분한 값(BETWEEN은 '하한,상한').
-- 원문이 바뀌어 재검수 전이면 recheck_required=TRUE로 두고 직전 규칙으로 계속 판정한다.
CREATE TABLE eligibility_rules (
    id               BIGINT        NOT NULL AUTO_INCREMENT,
    policy_id        BIGINT        NOT NULL,
    group_no         INT           NOT NULL DEFAULT 1,
    group_logic      VARCHAR(10)   NOT NULL DEFAULT 'AND',
    sort_order       INT           NOT NULL DEFAULT 0,
    condition_name   VARCHAR(100)  NOT NULL,
    condition_type   VARCHAR(10)   NOT NULL,
    profile_field    VARCHAR(50)   NOT NULL,
    rule_operator    VARCHAR(20)   NOT NULL,
    rule_value       VARCHAR(500),
    unit             VARCHAR(30),
    criterion_text   VARCHAR(1000) NOT NULL,
    source_excerpt   VARCHAR(2000),
    source_url       VARCHAR(1000),
    rule_status      VARCHAR(20)   NOT NULL,
    rule_version     INT           NOT NULL DEFAULT 1,
    recheck_required BOOLEAN       NOT NULL DEFAULT FALSE,
    reviewed_by      VARCHAR(100),
    approved_at      DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_eligibility_rules_policy FOREIGN KEY (policy_id) REFERENCES policies (id)
);
CREATE INDEX idx_eligibility_rules_policy ON eligibility_rules (policy_id, rule_status);

-- ELG-01·02 회원별 정책 판정 결과. 판정할 때마다 덮어쓴다(규칙 버전·판정 시각과 함께).
CREATE TABLE user_policy_match (
    member_id      BIGINT       NOT NULL,
    policy_id      BIGINT       NOT NULL,
    status         VARCHAR(20)  NOT NULL,
    reasons_json   TEXT         NOT NULL,
    missing_fields VARCHAR(500),
    rule_version   INT,
    rule_recheck   BOOLEAN      NOT NULL DEFAULT FALSE,
    judged_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (member_id, policy_id),
    CONSTRAINT fk_user_policy_match_policy FOREIGN KEY (policy_id) REFERENCES policies (id)
);

-- 판정 작업(비동기). 진행률 = processed_count / total_count.
CREATE TABLE eligibility_jobs (
    job_id          VARCHAR(40)  NOT NULL,
    member_id       BIGINT       NOT NULL,
    status          VARCHAR(20)  NOT NULL,
    trigger_reason  VARCHAR(50)  NOT NULL,
    total_count     INT          NOT NULL DEFAULT 0,
    processed_count INT          NOT NULL DEFAULT 0,
    requested_at    DATETIME(6)  NOT NULL,
    finished_at     DATETIME(6),
    PRIMARY KEY (job_id)
);
CREATE INDEX idx_eligibility_jobs_member ON eligibility_jobs (member_id, requested_at);
