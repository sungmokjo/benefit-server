-- NTF-01·02 주기 작업이 만든 알림 기록 — 같은 알림을 두 번 넣지 않기 위한 키 (MySQL)
-- V27~V29는 feature/consent 브랜치가 쓴다.
CREATE TABLE notification_dispatches (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    member_id  BIGINT       NOT NULL,
    dedupe_key VARCHAR(150) NOT NULL,   -- 예: DEADLINE:1024:2027-01-07:7
    created_at DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_notification_dispatches_member_key UNIQUE (member_id, dedupe_key)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
