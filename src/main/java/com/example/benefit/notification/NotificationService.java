package com.example.benefit.notification;

import com.example.benefit.common.enums.NotificationType;
import com.example.benefit.common.response.PageMeta;
import com.example.benefit.notification.dto.NotificationInbox;
import com.example.benefit.notification.dto.NotificationReadRequest;
import com.example.benefit.notification.dto.NotificationReadResponse;

/**
 * 알림함 서비스 계약 (NTF-01~03). 웹 서비스 안의 알림만 쓴다.
 */
public interface NotificationService {

    /** API-054: 알림함(최신순). type이 null이면 전체. */
    InboxPage inbox(Long memberId, NotificationType type, boolean unreadOnly, int page, int size);

    /** API-055: 읽음 처리(개별 또는 전체). */
    NotificationReadResponse markRead(Long memberId, NotificationReadRequest request);

    /**
     * 알림함에 기록한다(알림을 만드는 코드용, API 아님). 기록 전에 NotificationSettingService.isEnabled()로 확인한다.
     *
     * @return 알림 ID
     */
    Long addToInbox(Long memberId, NotificationType type, String title, String body, Long policyId,
                    NotificationDelivery delivery);

    record InboxPage(NotificationInbox inbox, PageMeta meta) {
    }
}
