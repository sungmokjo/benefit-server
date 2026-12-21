-- ONB-02 가입 약관의 만 14세 이상 확인 항목 (API-010) (MySQL)
-- ONB-02 가입 약관의 '[필수] 만 14세 이상입니다' 확인 항목.
INSERT INTO consent_terms (consent_type, version, title, mandatory, summary, purpose, collected_items, retention, effective_from)
VALUES ('AGE_14_OR_OLDER', '2026-12-01', '만 14세 이상 확인', TRUE, '만 14세 이상만 가입할 수 있어요', NULL, NULL, NULL, '2026-12-01');
