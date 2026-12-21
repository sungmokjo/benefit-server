package com.example.benefit.notification;

import com.example.benefit.common.enums.NotificationType;
import com.example.benefit.common.response.PageMeta;
import com.example.benefit.notification.dto.NotificationInbox;
import com.example.benefit.notification.dto.NotificationReadRequest;
import com.example.benefit.notification.dto.NotificationReadResponse;
import com.example.benefit.notification.dto.PushDeviceRequest;
import com.example.benefit.notification.dto.PushDeviceResponse;

/**
 * 알림함·푸시 기기 서비스 계약 (NTF-01~03).
 */
public interface NotificationService {

    /** API-054: 알림함(최신순). type이 null이면 전체. */
    InboxPage inbox(Long memberId, NotificationType type, boolean unreadOnly, int page, int size);

    /** API-055: 읽음 처리(개별 또는 전체). */
    NotificationReadResponse markRead(Long memberId, NotificationReadRequest request);

    /** API-056: 푸시 기기 등록. 같은 토큰이면 갱신만 한다. */
    PushDeviceResponse registerDevice(Long memberId, PushDeviceRequest request);

    /**
     * 알림함에 기록한다(발송 담당 코드용, API 아님). 발송에 실패한 알림도 FAILED_INBOX_ONLY로 기록한다.
     *
     * @return 알림 ID
     */
    Long addToInbox(Long memberId, NotificationType type, String title, String body, Long policyId,
                    NotificationDelivery delivery);

    record InboxPage(NotificationInbox inbox, PageMeta meta) {
    }
}
