-- 이메일 알림을 쓰지 않기로 해 알림 설정에서 이메일 채널을 뺀다 (앱 푸시만) (MySQL)
ALTER TABLE notification_settings DROP COLUMN email_enabled;
