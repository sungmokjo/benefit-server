-- PRF-02 개인정보 내보내기 (API-023·024) (MySQL)
-- 파일 내용은 상황 입력과 같은 키로 암호화해 저장하고, 기한(준비 후 24시간)이 지나거나 탈퇴하면 지운다.
-- 다운로드 링크 토큰은 SHA-256 해시만 저장하고 한 번 쓰면 지운다.
CREATE TABLE privacy_exports (
    id                  BIGINT       NOT NULL AUTO_INCREMENT,
    member_id           BIGINT       NOT NULL,
    format              VARCHAR(10)  NOT NULL,   -- JSON / CSV
    status              VARCHAR(20)  NOT NULL,   -- PROCESSING / READY / FAILED
    idempotency_key     VARCHAR(100) NULL,
    content_enc         LONGTEXT     NULL,       -- AES-GCM 암호문(base64)
    download_token_hash VARCHAR(64)  NULL,
    ready_at            DATETIME(6)  NULL,
    expires_at          DATETIME(6)  NULL,       -- ready_at + 24시간
    created_at          DATETIME(6)  NOT NULL,
    updated_at          DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_privacy_exports_member_idempotency UNIQUE (member_id, idempotency_key),
    KEY idx_privacy_exports_member_status (member_id, status)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
