package com.example.benefit.domain.notice.service;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 예약 시각이 된 공지를 1분마다 게시 중으로 바꾼다(API-133). 회원 화면에는 이 작업이 늦어도 예약 시각부터 보인다.
 * benefit.scheduler.enabled=false면 등록되지 않는다.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "benefit.scheduler", name = "enabled", havingValue = "true", matchIfMissing = true)
class NoticePublishJob {

    private final NoticeAdminService noticeAdminService;

    @Scheduled(cron = "0 * * * * *", zone = "Asia/Seoul")
    void publishDue() {
        noticeAdminService.findDueIds().forEach(noticeAdminService::publishDue);
    }
}
