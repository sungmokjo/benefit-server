-- 민감정보 처리 동의에 임신·출산 항목을 더한다 (ONB-02, ONB-04)
-- 임신·출산은 건강 정보라 동의 문구에 적은 뒤에 묻는다. 예전 버전은 회원이 동의한 기록이라 고치지 않고 새 버전을 추가한다.
-- 예전 버전에 동의한 회원은 장애 여부 등 그때 적힌 항목은 그대로 쓰고, 임신·출산은 새 버전에 다시 동의해야 답할 수 있다(ConsentService.SENSITIVE_FIELDS).
INSERT INTO consent_terms (consent_type, version, title, mandatory, summary, purpose, collected_items, retention, effective_from)
VALUES ('SENSITIVE', '2026-12-29', '민감정보 처리', FALSE, '장애·보훈, 임신·출산 등 민감정보를 혜택 판정에만 사용', '민감정보가 필요한 혜택 조건 판정',
        '장애 여부|국가보훈대상 여부|다문화가족 여부|북한이탈주민 여부|임신·출산 여부(본인 또는 배우자의 임신, 출산, 유산·사산, 임신 준비·난임 치료)',
        '동의 철회 또는 탈퇴 시 즉시 파기', '2026-12-29');
