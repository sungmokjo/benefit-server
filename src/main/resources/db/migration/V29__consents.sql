-- ONB-02 동의 항목 원문(버전별). 약관을 개정하면 새 버전 행을 추가하고, effective_from부터 그 행이 현재 버전이 된다.
-- 아래 초기 문구는 개발용 초안이다. 운영 전 법무 검토를 거친 문구로 새 버전을 등록한다.
CREATE TABLE consent_terms (
    consent_type    VARCHAR(30)   NOT NULL,
    version         DATE          NOT NULL,
    title           VARCHAR(100)  NOT NULL,
    mandatory       BOOLEAN       NOT NULL,
    summary         VARCHAR(500),
    purpose         VARCHAR(500),
    collected_items VARCHAR(1000),
    retention       VARCHAR(300),
    effective_from  DATE          NOT NULL,
    PRIMARY KEY (consent_type, version)
);

-- 동의 이력. 덮어쓰지 않고 행을 추가하며, 항목별 가장 최근 행이 현재 상태다.
CREATE TABLE consents (
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    member_id    BIGINT      NOT NULL,
    consent_type VARCHAR(30) NOT NULL,
    version      DATE        NOT NULL,
    agreed       BOOLEAN     NOT NULL,
    created_at   DATETIME(6) NOT NULL,
    PRIMARY KEY (id)
);
CREATE INDEX idx_consents_member_type ON consents (member_id, consent_type, id);

-- collected_items는 '|'로 구분한다.
INSERT INTO consent_terms (consent_type, version, title, mandatory, summary, purpose, collected_items, retention, effective_from)
VALUES ('TERMS', '2026-12-01', '서비스 이용약관', TRUE, '서비스 이용 조건', NULL, NULL, NULL, '2026-12-01');
INSERT INTO consent_terms (consent_type, version, title, mandatory, summary, purpose, collected_items, retention, effective_from)
VALUES ('PRIVACY_REQUIRED', '2026-12-01', '개인정보 수집·이용', TRUE, '맞춤 혜택 판정에 필요한 정보 수집', '맞춤 혜택 판정',
        '출생연월|거주 지역|가구·학력·경제·취업·주거 정보', '탈퇴 시 즉시 파기', '2026-12-01');
INSERT INTO consent_terms (consent_type, version, title, mandatory, summary, purpose, collected_items, retention, effective_from)
VALUES ('SENSITIVE', '2026-12-01', '민감정보 처리', FALSE, '장애·보훈 등 민감정보를 혜택 판정에만 사용', '민감정보가 필요한 혜택 조건 판정',
        '장애 여부|국가보훈대상 여부|다문화가족 여부|북한이탈주민 여부', '동의 철회 또는 탈퇴 시 즉시 파기', '2026-12-01');
INSERT INTO consent_terms (consent_type, version, title, mandatory, summary, purpose, collected_items, retention, effective_from)
VALUES ('NOTIFICATION', '2026-12-01', '맞춤 알림 수신', FALSE, '마감 임박·새 혜택 알림 수신', '마감 임박·새 혜택 알림 발송',
        '알림 수신 설정|관심 정책 목록', '동의 철회 또는 탈퇴 시 즉시 파기', '2026-12-01');
INSERT INTO consent_terms (consent_type, version, title, mandatory, summary, purpose, collected_items, retention, effective_from)
VALUES ('DOCUMENT_UPLOAD', '2026-12-01', '서류 업로드 처리', FALSE, '올린 서류를 신청 전에 미리 점검', '서류 누락·발급일·입력 정보 불일치 사전 점검',
        '올린 서류 파일(검토 직후 원본 삭제)|고유식별정보를 가린 서류 텍스트|검토 결과', '직접 정한 기간(기본 30일)이 지나면 자동 파기', '2026-12-01');
