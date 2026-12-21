-- 정책 기본 정보. 신청·서류 기능에 필요한 최소 컬럼만 두고, 정책 상세(BEN-02)·수집(DAT-01)에서 확장한다.
CREATE TABLE policies (
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    name              VARCHAR(300)  NOT NULL,
    organization      VARCHAR(200),
    apply_start_at    DATETIME(6),
    apply_end_at      DATETIME(6),
    apply_always_open BOOLEAN       NOT NULL DEFAULT FALSE,
    apply_period_text VARCHAR(500),
    source_url        VARCHAR(1000),
    created_at        DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    updated_at        DATETIME(6)   NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
    PRIMARY KEY (id)
);

-- APL-01 신청 방법. 채널·링크·기관은 수집본, 단계는 운영자 검수본(API-089).
CREATE TABLE policy_application_guides (
    id                   BIGINT        NOT NULL AUTO_INCREMENT,
    policy_id            BIGINT        NOT NULL,
    online_available     BOOLEAN,
    offline_available    BOOLEAN,
    apply_url            VARCHAR(1000),
    apply_url_healthy    BOOLEAN,
    apply_url_checked_at DATETIME(6),
    agency_name          VARCHAR(200),
    agency_contact       VARCHAR(100),
    agency_homepage_url  VARCHAR(1000),
    regional_agency_type VARCHAR(50),
    raw_apply_method     VARCHAR(4000),
    steps_verified       BOOLEAN       NOT NULL DEFAULT FALSE,
    steps_updated_at     DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT uk_application_guides_policy UNIQUE (policy_id),
    CONSTRAINT fk_application_guides_policy FOREIGN KEY (policy_id) REFERENCES policies (id)
);

CREATE TABLE policy_application_steps (
    guide_id   BIGINT        NOT NULL,
    step_order INT           NOT NULL,
    content    VARCHAR(1000) NOT NULL,
    source_url VARCHAR(1000) NOT NULL,
    PRIMARY KEY (guide_id, step_order),
    CONSTRAINT fk_application_steps_guide FOREIGN KEY (guide_id) REFERENCES policy_application_guides (id) ON DELETE CASCADE
);

CREATE TABLE policy_after_apply_steps (
    guide_id   BIGINT       NOT NULL,
    step_order INT          NOT NULL,
    content    VARCHAR(500) NOT NULL,
    PRIMARY KEY (guide_id, step_order),
    CONSTRAINT fk_after_apply_steps_guide FOREIGN KEY (guide_id) REFERENCES policy_application_guides (id) ON DELETE CASCADE
);

-- 단계별 마감이 다른 정책의 일정(예: 학생 신청 / 서류 제출·가구원 동의). 없으면 policies의 신청 기간을 쓴다.
CREATE TABLE policy_schedules (
    id            BIGINT        NOT NULL AUTO_INCREMENT,
    policy_id     BIGINT        NOT NULL,
    schedule_type VARCHAR(50)   NOT NULL,
    label         VARCHAR(100)  NOT NULL,
    start_at      DATETIME(6),
    end_at        DATETIME(6),
    source_url    VARCHAR(1000),
    sort_order    INT           NOT NULL DEFAULT 0,
    PRIMARY KEY (id),
    CONSTRAINT fk_policy_schedules_policy FOREIGN KEY (policy_id) REFERENCES policies (id)
);

-- 주소지 관할 기관 목록(운영 데이터). 기관 유형 × 시·군·구 코드.
CREATE TABLE regional_agencies (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    agency_type  VARCHAR(50)  NOT NULL,
    sigungu_code VARCHAR(10)  NOT NULL,
    name         VARCHAR(200) NOT NULL,
    contact      VARCHAR(100),
    address      VARCHAR(300),
    PRIMARY KEY (id),
    CONSTRAINT uk_regional_agencies_type_sigungu UNIQUE (agency_type, sigungu_code)
);

-- DOC-01 서류 마스터. 발급처·발급 사이트는 여기서만 관리한다.
CREATE TABLE document_masters (
    id        BIGINT        NOT NULL AUTO_INCREMENT,
    name      VARCHAR(200)  NOT NULL,
    issuer    VARCHAR(200),
    issue_url VARCHAR(1000),
    PRIMARY KEY (id),
    CONSTRAINT uk_document_masters_name UNIQUE (name)
);

-- 정책별 서류(운영자 정규화본, API-088).
CREATE TABLE policy_documents (
    id                 BIGINT        NOT NULL AUTO_INCREMENT,
    policy_id          BIGINT        NOT NULL,
    document_id        BIGINT        NOT NULL,
    requirement        VARCHAR(20)   NOT NULL,
    condition_text     VARCHAR(500),
    condition_field    VARCHAR(100),
    condition_operator VARCHAR(20),
    condition_value    VARCHAR(1000),
    gov_check          BOOLEAN       NOT NULL,
    needs_agency_check BOOLEAN       NOT NULL DEFAULT FALSE,
    validity_text      VARCHAR(200),
    source_text        VARCHAR(1000) NOT NULL,
    sort_order         INT           NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_policy_documents_policy_document UNIQUE (policy_id, document_id),
    CONSTRAINT fk_policy_documents_policy FOREIGN KEY (policy_id) REFERENCES policies (id),
    CONSTRAINT fk_policy_documents_document FOREIGN KEY (document_id) REFERENCES document_masters (id)
);

-- 회원의 정책별 서류 준비 체크(API-043).
CREATE TABLE member_document_checks (
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    member_id   BIGINT      NOT NULL,
    policy_id   BIGINT      NOT NULL,
    document_id BIGINT      NOT NULL,
    checked     BOOLEAN     NOT NULL,
    updated_at  DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_member_document_checks UNIQUE (member_id, policy_id, document_id),
    CONSTRAINT fk_member_document_checks_policy FOREIGN KEY (policy_id) REFERENCES policies (id),
    CONSTRAINT fk_member_document_checks_document FOREIGN KEY (document_id) REFERENCES document_masters (id)
);
