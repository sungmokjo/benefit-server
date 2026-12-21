package com.example.benefit.privacy.export;

import com.example.benefit.privacy.PrivacySuspensionService;
import org.springframework.stereotype.Component;

/** 내보내기: 개인정보 처리 정지 요청 내역. */
@Component
class SuspensionRequestsExportSection implements PrivacyExportSection {

    private final PrivacySuspensionService suspensionService;

    SuspensionRequestsExportSection(PrivacySuspensionService suspensionService) {
        this.suspensionService = suspensionService;
    }

    @Override
    public String name() {
        return "privacySuspensionRequests";
    }

    @Override
    public int order() {
        return 90;
    }

    @Override
    public Object export(Long memberId) {
        return suspensionService.myRequests(memberId);
    }
}
