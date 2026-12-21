package com.example.benefit.favorite;

import com.example.benefit.common.enums.NotificationType;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.favorite.dto.FavoriteSaveResponse;
import com.example.benefit.notification.dto.NotificationSettings;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 관심 정책 저장 시 예약할 기본 알림 계산 (API-049, NTF-02).
 * 신청 시작일·마감 D-n(알림 설정의 offsets) 당일 10:00(KST)에 보낸다. 10:00이라 야간(21~8시)에 걸리지 않는다.
 * 이미 지난 시각은 빼고 시간순으로 준다.
 * TODO(정책별 추가 마감 데이터가 생기면): EXTRA_DEADLINE도 계산한다.
 */
final class FavoriteAlertPlanner {

    static final LocalTime SEND_TIME = LocalTime.of(10, 0);
    static final String CONSENT_OFF = "NOTIFICATION_CONSENT_OFF";
    static final String NO_SCHEDULE = "NO_SCHEDULE";

    private FavoriteAlertPlanner() {
    }

    record Plan(List<FavoriteSaveResponse.ScheduledAlert> alerts, String skippedReason) {
    }

    /**
     * @param applyStartAt  신청 시작(한국 시간), 없으면 null
     * @param applyEndAt    신청 마감(한국 시간), 없으면 null
     * @param alwaysOpen    상시 신청 여부
     */
    static Plan plan(LocalDateTime applyStartAt, LocalDateTime applyEndAt, boolean alwaysOpen,
                     NotificationSettings settings, OffsetDateTime now) {
        if (!settings.notificationConsent()) {
            return new Plan(List.of(), CONSENT_OFF);
        }
        if (alwaysOpen || (applyStartAt == null && applyEndAt == null)) {
            return new Plan(List.of(), NO_SCHEDULE);
        }
        if (!settings.categories().applicationSchedule()) {
            return new Plan(List.of(), null);
        }

        List<FavoriteSaveResponse.ScheduledAlert> alerts = new ArrayList<>();
        if (applyStartAt != null) {
            addIfFuture(alerts, NotificationType.APPLY_START, null, at(applyStartAt.toLocalDate().atTime(SEND_TIME)), now);
        }
        if (applyEndAt != null && settings.deadlineAlerts().enabled()) {
            for (Integer offset : settings.deadlineAlerts().offsets()) {
                OffsetDateTime sendAt = at(applyEndAt.toLocalDate().minusDays(offset).atTime(SEND_TIME));
                addIfFuture(alerts, NotificationType.DEADLINE, offset, sendAt, now);
            }
        }
        alerts.sort(Comparator.comparing(FavoriteSaveResponse.ScheduledAlert::sendAt));
        return new Plan(List.copyOf(alerts), null);
    }

    private static void addIfFuture(List<FavoriteSaveResponse.ScheduledAlert> alerts, NotificationType type,
                                    Integer offsetDays, OffsetDateTime sendAt, OffsetDateTime now) {
        if (sendAt.isAfter(now)) {
            alerts.add(new FavoriteSaveResponse.ScheduledAlert(type, offsetDays, sendAt));
        }
    }

    private static OffsetDateTime at(LocalDateTime kst) {
        return kst.atZone(KstTime.ZONE).toOffsetDateTime();
    }
}
