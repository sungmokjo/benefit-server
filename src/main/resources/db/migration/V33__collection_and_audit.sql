-- DAT-01 정책 수집(원천 상태·수집 실행·원본)과 운영 감사 로그 (API-083) (MySQL)
-- DAT-01 원천별 수집 상태. 같은 원천은 한 번에 하나만 수집한다(running_run_id로 잠금).
CREATE TABLE collection_sources (
    source          VARCHAR(30)  NOT NULL,
    source_status   VARCHAR(20)  NOT NULL,
    running_run_id  VARCHAR(60),
    last_success_at DATETIME(6),
    PRIMARY KEY (source)
);
INSERT INTO collection_sources (source, source_status) VALUES ('GOV24', 'OK');
INSERT INTO collection_sources (source, source_status) VALUES ('BOKJIRO_CENTRAL', 'OK');
INSERT INTO collection_sources (source, source_status) VALUES ('BOKJIRO_LOCAL', 'OK');
INSERT INTO collection_sources (source, source_status) VALUES ('YOUTH_CENTER', 'OK');
INSERT INTO collection_sources (source, source_status) VALUES ('KOSAF', 'OK');

CREATE TABLE collection_runs (
    run_id        VARCHAR(60)   NOT NULL,
    source        VARCHAR(30)   NOT NULL,
    run_mode      VARCHAR(20)   NOT NULL,
    since_date    DATE,
    status        VARCHAR(20)   NOT NULL,
    requested_by  VARCHAR(100)  NOT NULL,
    started_at    DATETIME(6)   NOT NULL,
    finished_at   DATETIME(6),
    fetched_count INT,
    stored_count  INT,
    error_message VARCHAR(1000),
    PRIMARY KEY (run_id)
);
CREATE INDEX idx_collection_runs_source ON collection_runs (source, started_at);

-- 원천 응답 원본(원천, 원천 ID, 수집 시각, 해시). 내용이 같은 응답은 다시 쌓지 않는다.
CREATE TABLE policy_raw (
    id           BIGINT        NOT NULL AUTO_INCREMENT,
    source       VARCHAR(30)   NOT NULL,
    source_id    VARCHAR(100)  NOT NULL,
    run_id       VARCHAR(60)   NOT NULL,
    content_hash CHAR(64)      NOT NULL,
    payload      MEDIUMTEXT    NOT NULL,
    collected_at DATETIME(6)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_policy_raw_content UNIQUE (source, source_id, content_hash)
);

-- 운영 감사 로그(명세 공통 규칙). 행을 고치거나 지우지 않는다.
CREATE TABLE audit_logs (
    id          BIGINT        NOT NULL AUTO_INCREMENT,
    actor       VARCHAR(100)  NOT NULL,
    action      VARCHAR(50)   NOT NULL,
    target_type VARCHAR(50)   NOT NULL,
    target_id   VARCHAR(100)  NOT NULL,
    detail      VARCHAR(1000),
    created_at  DATETIME(6)   NOT NULL,
    PRIMARY KEY (id)
);
CREATE INDEX idx_audit_logs_target ON audit_logs (target_type, target_id);
