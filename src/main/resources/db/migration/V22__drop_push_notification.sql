-- 웹 서비스 안의 알림(알림함)만 쓰기로 해 앱 푸시 관련 저장소를 뺀다 (MySQL)
DROP TABLE push_devices;

ALTER TABLE notification_settings
    DROP COLUMN push_enabled,
    DROP COLUMN quiet_hours_enabled,
    DROP COLUMN quiet_start,
    DROP COLUMN quiet_end;
