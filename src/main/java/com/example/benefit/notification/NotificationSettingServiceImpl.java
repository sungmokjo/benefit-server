package com.example.benefit.notification;

import com.example.benefit.common.enums.NotificationType;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.notification.dto.NotificationSettings;
import com.example.benefit.notification.dto.NotificationSettingsUpdateRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * {@link NotificationSettingService} JPA 구현체.
 * TODO(발송 기능 구현 시): 설정이 바뀌면 예약 알림을 다시 만든다(API-053 처리 규칙).
 */
@Service
@Transactional
public class NotificationSettingServiceImpl implements NotificationSettingService {

    private static final Set<Integer> ALLOWED_OFFSETS = Set.of(7, 3, 1);
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    private final NotificationSettingRepository repository;
    private final ObjectProvider<NotificationConsentReader> consentReader;

    public NotificationSettingServiceImpl(NotificationSettingRepository repository,
                                          ObjectProvider<NotificationConsentReader> consentReader) {
        this.repository = repository;
        this.consentReader = consentReader;
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationSettings get(Long memberId) {
        NotificationSettingEntity e = repository.findById(memberId)
                .orElseGet(() -> NotificationSettingEntity.defaults(memberId));
        return toDto(e, consent(memberId));
    }

    @Override
    public NotificationSettings update(Long memberId, NotificationSettingsUpdateRequest request) {
        boolean consent = consent(memberId);
        boolean channelOn = request.channels().push();
        if (!consent && channelOn) {
            throw new ApiException(ErrorCode.NOTIFICATION_CONSENT_REQUIRED);
        }
        List<Integer> offsets = validOffsets(request.deadlineAlerts());
        LocalTime quietStart = LocalTime.parse(request.quietHours().start());
        LocalTime quietEnd = LocalTime.parse(request.quietHours().end());
        if (request.quietHours().enabled() && quietStart.equals(quietEnd)) {
            throw invalid("quietHours", "시작과 끝 시각이 같아요");
        }

        NotificationSettingEntity e = repository.findById(memberId)
                .orElseGet(() -> NotificationSettingEntity.defaults(memberId));
        e.replace(
                request.channels().push(),
                request.quietHours().enabled(), quietStart, quietEnd,
                request.deadlineAlerts().enabled(), offsets,
                request.documentReminder(), request.newPolicyDigest(),
                request.categories().applicationSchedule(), request.categories().extraDeadline(),
                request.categories().newMatch(), request.categories().policyChanged(),
                request.categories().inquiryAnswered());
        return toDto(repository.save(e), consent);
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isEnabled(Long memberId, NotificationType type) {
        return repository.findById(memberId)
                .orElseGet(() -> NotificationSettingEntity.defaults(memberId))
                .isCategoryEnabled(NotificationCategory.of(type));
    }

    /** 7·3·1 중에서만, 중복 없이, 큰 순서로. 마감 알림을 켰으면 하나 이상. */
    private static List<Integer> validOffsets(NotificationSettingsUpdateRequest.DeadlineAlerts alerts) {
        List<Integer> offsets = alerts.offsets().stream().distinct().sorted(Comparator.reverseOrder()).toList();
        if (offsets.stream().anyMatch(o -> o == null || !ALLOWED_OFFSETS.contains(o))) {
            throw invalid("deadlineAlerts.offsets", "7, 3, 1 중에서 골라 주세요");
        }
        if (alerts.enabled() && offsets.isEmpty()) {
            throw invalid("deadlineAlerts.offsets", "알림 받을 시점을 하나 이상 골라 주세요");
        }
        return offsets;
    }

    private boolean consent(Long memberId) {
        return consentReader.getIfAvailable(() -> NotificationConsentReader.ASSUME_CONSENTED)
                .hasNotificationConsent(memberId);
    }

    private static NotificationSettings toDto(NotificationSettingEntity e, boolean consent) {
        return new NotificationSettings(
                new NotificationSettings.Channels(e.isPushEnabled()),
                new NotificationSettings.QuietHours(e.isQuietHoursEnabled(),
                        e.getQuietStart().format(HH_MM), e.getQuietEnd().format(HH_MM)),
                new NotificationSettings.DeadlineAlerts(e.isDeadlineAlertsEnabled(), e.getDeadlineOffsets()),
                e.isDocumentReminder(),
                e.getNewPolicyDigest(),
                new NotificationSettings.Categories(e.isApplicationSchedule(), e.isExtraDeadline(), e.isNewMatch(),
                        e.isPolicyChanged(), e.isInquiryAnswered()),
                consent);
    }

    private static ApiException invalid(String field, String message) {
        return new ApiException(ErrorCode.INVALID_INPUT, ErrorCode.INVALID_INPUT.userMessage(),
                List.of(new ApiException.FieldError(field, "RANGE", message)));
    }
}
