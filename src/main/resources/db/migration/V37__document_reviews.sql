-- DOC-02 서류 사전 검토와 건강 정보 서류 표시 (API-045~047) (MySQL)
-- 건강 정보가 담긴 서류는 민감정보 동의 없이 검토하지 않는다(DOC-02).
ALTER TABLE document_masters ADD COLUMN health_related BOOLEAN NOT NULL DEFAULT FALSE;
INSERT INTO document_masters (name, issuer, issue_url, health_related) VALUES ('진단서', '진료받은 의료기관', NULL, TRUE);
INSERT INTO document_masters (name, issuer, issue_url, health_related) VALUES ('장애인증명서', '정부24', 'https://www.gov.kr', TRUE);

-- DOC-02 서류 사전 검토. 원본 파일은 저장하지 않고, 고유식별정보를 가린 텍스트와 결과만 보관 기간까지 둔다.
CREATE TABLE document_reviews (
    id                  BIGINT       NOT NULL AUTO_INCREMENT,
    member_id           BIGINT       NOT NULL,
    policy_id           BIGINT       NOT NULL,
    document_id_hint    BIGINT,
    status              VARCHAR(30)  NOT NULL,
    document_id         BIGINT,
    document_confidence DECIMAL(4, 3),
    review_result       VARCHAR(20),
    masked              BOOLEAN      NOT NULL DEFAULT FALSE,
    masked_text         TEXT,
    retention_days      INT          NOT NULL,
    created_at          DATETIME(6)  NOT NULL,
    completed_at        DATETIME(6),
    expires_at          DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_document_reviews_policy FOREIGN KEY (policy_id) REFERENCES policies (id)
);
CREATE INDEX idx_document_reviews_member ON document_reviews (member_id, policy_id);
CREATE INDEX idx_document_reviews_expires ON document_reviews (expires_at);

CREATE TABLE document_review_findings (
    review_id     BIGINT       NOT NULL,
    finding_order INT          NOT NULL,
    check_type    VARCHAR(40)  NOT NULL,
    review_result VARCHAR(20)  NOT NULL,
    message       VARCHAR(500) NOT NULL,
    PRIMARY KEY (review_id, finding_order),
    CONSTRAINT fk_document_review_findings_review FOREIGN KEY (review_id) REFERENCES document_reviews (id) ON DELETE CASCADE
);
