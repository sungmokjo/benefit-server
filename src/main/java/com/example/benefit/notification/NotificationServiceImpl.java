package com.example.benefit.notification;

import com.example.benefit.common.enums.NotificationType;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.response.PageMeta;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.notification.dto.NotificationInbox;
import com.example.benefit.notification.dto.NotificationItem;
import com.example.benefit.notification.dto.NotificationReadRequest;
import com.example.benefit.notification.dto.NotificationReadResponse;
import com.example.benefit.notification.dto.PushDeviceRequest;
import com.example.benefit.notification.dto.PushDeviceResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * {@link NotificationService} JPA 구현체.
 */
@Service
@Transactional
public class NotificationServiceImpl implements NotificationService {

    private static final int MAX_SIZE = 50;
    private static final Sort ORDER = Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));

    private final NotificationRepository notificationRepository;
    private final PushDeviceRepository pushDeviceRepository;

    public NotificationServiceImpl(NotificationRepository notificationRepository,
                                   PushDeviceRepository pushDeviceRepository) {
        this.notificationRepository = notificationRepository;
        this.pushDeviceRepository = pushDeviceRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public InboxPage inbox(Long memberId, NotificationType type, boolean unreadOnly, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_SIZE);
        Page<NotificationEntity> result = notificationRepository.search(
                memberId, type, unreadOnly, PageRequest.of(safePage, safeSize, ORDER));
        List<NotificationItem> items = result.getContent().stream().map(NotificationServiceImpl::toItem).toList();
        long unread = notificationRepository.countByMemberIdAndReadAtIsNull(memberId);
        return new InboxPage(new NotificationInbox(unread, items),
                PageMeta.of(safePage, safeSize, result.getTotalElements()));
    }

    @Override
    public NotificationReadResponse markRead(Long memberId, NotificationReadRequest request) {
        int updated;
        if (Boolean.TRUE.equals(request.all())) {
            updated = notificationRepository.markAllRead(memberId, KstTime.now());
        } else {
            List<Long> ids = request.notificationIds();
            if (ids == null || ids.isEmpty()) {
                throw new ApiException(ErrorCode.INVALID_INPUT, ErrorCode.INVALID_INPUT.userMessage(),
                        List.of(new ApiException.FieldError("notificationIds", "REQUIRED",
                                "읽음 처리할 알림을 고르거나 all을 true로 보내 주세요")));
            }
            // 남의 알림 ID가 섞여 있어도 내 것만 처리된다
            updated = notificationRepository.markRead(memberId, ids, KstTime.now());
        }
        return new NotificationReadResponse(updated, notificationRepository.countByMemberIdAndReadAtIsNull(memberId));
    }

    @Override
    public PushDeviceResponse registerDevice(Long memberId, PushDeviceRequest request) {
        String token = request.pushToken().trim();
        PushDeviceEntity device = pushDeviceRepository.findByPushToken(token)
                .map(existing -> {
                    existing.refresh(memberId, request.platform(), request.appVersion());
                    return existing;
                })
                .orElseGet(() -> pushDeviceRepository.save(
                        PushDeviceEntity.create(memberId, request.platform(), token, request.appVersion())));
        return new PushDeviceResponse(device.getId());
    }

    @Override
    public Long addToInbox(Long memberId, NotificationType type, String title, String body, Long policyId,
                           NotificationDelivery delivery) {
        return notificationRepository.save(
                NotificationEntity.create(memberId, type, title, body, policyId, delivery)).getId();
    }

    private static NotificationItem toItem(NotificationEntity e) {
        return new NotificationItem(e.getId(), e.getType(), NotificationCategory.of(e.getType()), e.getTitle(), e.getBody(), e.getPolicyId(),
                KstTime.of(e.getCreatedAt()), KstTime.of(e.getReadAt()), e.getDelivery());
    }
}
