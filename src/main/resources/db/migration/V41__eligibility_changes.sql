-- ELG-01 판정 변경 이력, 마이페이지 '최근 판정이 바뀐 정책' (GET /api/v1/me/eligibility/changes, 노션 API 번호 없음) (MySQL)
-- ELG-01 판정 변경 이력(마이페이지 '최근 판정이 바뀐 정책'). 이전 판정과 상태가 달라졌을 때만 남기고, 첫 판정은 남기지 않는다.
-- reason_sentence는 바뀐 상태를 만든 조건 문장(대상 아님·일부 조건 미충족은 미충족 조건, 추가 정보 확인 필요는 확인 필요 조건).
-- 모집 예정·신청 기간 종료처럼 상태 자체가 이유면 NULL. 회원 상황을 알 수 있는 문장이라 암호화해 저장한다.
-- 90일이 지나면 매일 갱신 때 지운다.
CREATE TABLE eligibility_changes (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    member_id       BIGINT       NOT NULL,
    policy_id       BIGINT       NOT NULL,
    from_status     VARCHAR(20)  NOT NULL,
    to_status       VARCHAR(20)  NOT NULL,
    reason_sentence TEXT,
    trigger_reason  VARCHAR(50)  NOT NULL,
    changed_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT fk_eligibility_changes_policy FOREIGN KEY (policy_id) REFERENCES policies (id)
);
CREATE INDEX idx_eligibility_changes_member ON eligibility_changes (member_id, changed_at);
