-- MY-01 신청 이력 / MY-02 실제 수령 혜택 테이블 (MySQL)

CREATE TABLE applications (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    member_id   BIGINT       NOT NULL,
    policy_id   BIGINT       NOT NULL,
    status      VARCHAR(20)  NOT NULL,
    applied_at  DATE         NULL,
    memo        TEXT         NULL,
    created_at  TIMESTAMP(6) NOT NULL,
    updated_at  TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_applications_member (member_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE received_benefits (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    member_id   BIGINT       NOT NULL,
    policy_id   BIGINT       NULL,
    policy_name VARCHAR(255) NULL,
    amount      BIGINT       NOT NULL,
    received_at DATE         NULL,
    memo        TEXT         NULL,
    created_at  TIMESTAMP(6) NOT NULL,
    updated_at  TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    KEY idx_received_benefits_member (member_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
