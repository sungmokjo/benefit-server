-- 화면 알림 분류 5개별 켜기·끄기 (S10 알림 설정) (MySQL)
ALTER TABLE notification_settings
    ADD COLUMN category_application_schedule BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN category_extra_deadline       BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN category_new_match            BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN category_policy_changed       BOOLEAN NOT NULL DEFAULT TRUE,
    ADD COLUMN category_inquiry_answered     BOOLEAN NOT NULL DEFAULT TRUE;
