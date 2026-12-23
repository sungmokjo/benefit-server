package com.example.benefit.notification;

import com.example.benefit.common.enums.NotificationType;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.notification.dto.NotificationSettings;
import com.example.benefit.notification.dto.NotificationSettingsUpdateRequest;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * {@link NotificationSettingService} JPA 구현체.
 * TODO(알림 생성 스케줄러 구현 시): 설정이 바뀌면 예약된 알림을 다시 계산한다(API-053 처리 규칙).
 */
@Service
@Transactional
public class NotificationSettingServiceImpl implements NotificationSettingService {

    private static final Set<Integer> ALLOWED_OFFSETS = Set.of(7, 3, 1);

    private final NotificationSettingRepository repository;
    private final ObjectProvider<NotificationConsentReader> consentReader;
    private final MemberRepository memberRepository;

    public NotificationSettingServiceImpl(NotificationSettingRepository repository,
                                          ObjectProvider<NotificationConsentReader> consentReader,
                                          MemberRepository memberRepository) {
        this.repository = repository;
        this.consentReader = consentReader;
        this.memberRepository = memberRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public NotificationSettings get(Long memberId) {
        return toDto(load(memberId), consent(memberId));
    }

    @Override
    public NotificationSettings update(Long memberId, NotificationSettingsUpdateRequest request) {
        memberRepository.lock(memberId);
        boolean consent = consent(memberId);
        NotificationSettingsUpdateRequest.Categories c = request.categories();
        boolean anyOn = c.applicationSchedule() || c.extraDeadline() || c.newMatch()
                || c.policyChanged() || c.inquiryAnswered();
        if (!consent && anyOn) {
            throw new ApiException(ErrorCode.NOTIFICATION_CONSENT_REQUIRED);
        }
        List<Integer> offsets = validOffsets(request.deadlineAlerts());

        NotificationSettingEntity e = load(memberId);
        e.replace(
                request.deadlineAlerts().enabled(), offsets,
                request.documentReminder(), request.newPolicyDigest(),
                c.applicationSchedule(), c.extraDeadline(), c.newMatch(), c.policyChanged(), c.inquiryAnswered());
        return toDto(repository.save(e), consent);
    }

    /** 알림 수신 동의를 했고, 그 종류의 화면 분류를 켜 두었을 때만 true. */
    @Override
    @Transactional(readOnly = true)
    public boolean isEnabled(Long memberId, NotificationType type) {
        return consent(memberId) && load(memberId).isCategoryEnabled(NotificationCategory.of(type));
    }

    private NotificationSettingEntity load(Long memberId) {
        return repository.findById(memberId).orElseGet(() -> NotificationSettingEntity.defaults(memberId));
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
