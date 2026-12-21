-- ONB-01 회원·인증 (카카오·네이버 소셜 로그인, API-005~009·112~114)

-- 회원 계정. 동의·상황 입력 등 다른 회원 데이터는 member_id로 참조한다.
CREATE TABLE members (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    email            VARCHAR(320),                 -- 알림 수신용. 없을 수 있다
    birth_year_month VARCHAR(7)   NOT NULL,        -- YYYY-MM
    status           VARCHAR(30)  NOT NULL,        -- ACTIVE
    role             VARCHAR(20)  NOT NULL,        -- USER / ADMIN
    created_at       DATETIME(6)  NOT NULL,
    updated_at       DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_members_email UNIQUE (email)
);

-- 회원에 연결된 소셜 계정. 회원 탈퇴 시 함께 지운다.
CREATE TABLE member_social_accounts (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    member_id        BIGINT       NOT NULL,
    provider         VARCHAR(20)  NOT NULL,          -- KAKAO / NAVER
    provider_user_id VARCHAR(255) NOT NULL,
    created_at       DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_social_accounts_provider_user UNIQUE (provider, provider_user_id),
    CONSTRAINT uk_social_accounts_member_provider UNIQUE (member_id, provider),
    CONSTRAINT fk_social_accounts_member FOREIGN KEY (member_id) REFERENCES members (id) ON DELETE CASCADE
);

-- Refresh 토큰(해시만 저장). 쓸 때마다 used_at을 찍고 새 행을 만든다(회전).
CREATE TABLE refresh_tokens (
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    member_id  BIGINT      NOT NULL,
    token_hash VARCHAR(64) NOT NULL,
    expires_at DATETIME(6) NOT NULL,
    used_at    DATETIME(6),
    revoked_at DATETIME(6),
    created_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_refresh_tokens_hash UNIQUE (token_hash),
    CONSTRAINT fk_refresh_tokens_member FOREIGN KEY (member_id) REFERENCES members (id) ON DELETE CASCADE
);
CREATE INDEX idx_refresh_tokens_member ON refresh_tokens (member_id);
