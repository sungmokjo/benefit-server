package com.example.benefit.notification;

import com.example.benefit.privacy.export.PrivacyExportSection;
import org.springframework.stereotype.Component;

/** 개인정보 내보내기(API-023): 알림 설정. */
@Component
class NotificationSettingsExportSection implements PrivacyExportSection {

    private final NotificationSettingService settingService;

    NotificationSettingsExportSection(NotificationSettingService settingService) {
        this.settingService = settingService;
    }

    @Override
    public String name() {
        return "notificationSettings";
    }

    @Override
    public int order() {
        return 30;
    }

    @Override
    public Object export(Long memberId) {
        return settingService.get(memberId);
    }
}
