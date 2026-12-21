-- API-026 회원 탈퇴 파기 로그. 개인정보 없이 사용자 해시·일시·범위만 남긴다 (MySQL)
CREATE TABLE member_withdrawal_logs (
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    member_hash  CHAR(64)     NOT NULL,              -- SHA-256(provider:provider_id)
    withdrawn_at TIMESTAMP(6) NOT NULL,
    scope        VARCHAR(500) NOT NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
