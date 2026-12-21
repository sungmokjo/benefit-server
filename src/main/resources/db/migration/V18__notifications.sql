-- 알림: 설정(API-052·053), 알림함(054·055), 푸시 기기(056) (MySQL)

-- 회원당 한 행. 없으면 기본값을 쓴다.
CREATE TABLE notification_settings (
    member_id               BIGINT       NOT NULL,
    push_enabled            BOOLEAN      NOT NULL,
    email_enabled           BOOLEAN      NOT NULL,
    quiet_hours_enabled     BOOLEAN      NOT NULL,
    quiet_start             TIME         NOT NULL,
    quiet_end               TIME         NOT NULL,
    deadline_alerts_enabled BOOLEAN      NOT NULL,
    deadline_offsets        VARCHAR(20)  NOT NULL,   -- "7,3,1"
    document_reminder       BOOLEAN      NOT NULL,
    new_policy_digest       VARCHAR(20)  NOT NULL,   -- INSTANT / DAILY / WEEKLY / OFF
    created_at              TIMESTAMP(6) NOT NULL,
    updated_at              TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (member_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE notifications (
    id         BIGINT        NOT NULL AUTO_INCREMENT,
    member_id  BIGINT        NOT NULL,
    type       VARCHAR(30)   NOT NULL,               -- NotificationType
    title      VARCHAR(200)  NOT NULL,
    body       VARCHAR(1000) NOT NULL,
    policy_id  BIGINT        NULL,                   -- 묶음 알림이면 NULL
    delivery   VARCHAR(30)   NOT NULL,               -- SENT / FAILED_INBOX_ONLY
    read_at    TIMESTAMP(6)  NULL,
    created_at TIMESTAMP(6)  NOT NULL,
    PRIMARY KEY (id),
    KEY idx_notifications_member_created (member_id, created_at),
    KEY idx_notifications_member_unread (member_id, read_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE push_devices (
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    member_id   BIGINT       NOT NULL,
    platform    VARCHAR(20)  NOT NULL,               -- ANDROID / IOS / WEB
    push_token  VARCHAR(512) NOT NULL,
    app_version VARCHAR(30)  NULL,
    created_at  TIMESTAMP(6) NOT NULL,
    updated_at  TIMESTAMP(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_push_devices_token UNIQUE (push_token),
    KEY idx_push_devices_member (member_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;
