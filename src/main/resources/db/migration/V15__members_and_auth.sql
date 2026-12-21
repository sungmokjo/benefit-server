-- ONB-01 회원·인증 (카카오·네이버 소셜 로그인, API-005~009·112)

-- 회원 계정. (provider + provider_id)로 식별한다.
-- 동의·상황 입력 등 다른 회원 데이터는 member_id로 참조한다.
CREATE TABLE members (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    provider         VARCHAR(20)  NOT NULL,        -- KAKAO / NAVER
    provider_id      VARCHAR(255) NOT NULL,        -- 각 소셜의 회원 고유 ID
    email            VARCHAR(320),                 -- 알림 수신용. 없을 수 있다
    name             VARCHAR(100),                 -- 소셜 프로필 이름. 없을 수 있다
    birth_year_month VARCHAR(7)   NOT NULL,        -- YYYY-MM
    status           VARCHAR(30)  NOT NULL,        -- ACTIVE
    role             VARCHAR(20)  NOT NULL,        -- USER / ADMIN
    created_at       DATETIME(6)  NOT NULL,
    updated_at       DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_members_provider UNIQUE (provider, provider_id)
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
