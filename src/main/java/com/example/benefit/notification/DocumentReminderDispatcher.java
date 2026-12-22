package com.example.benefit.notification;

import com.example.benefit.common.enums.NotificationType;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.document.dto.PolicyDocumentChecklistResponse;
import com.example.benefit.domain.document.dto.Readiness;
import com.example.benefit.domain.document.service.PolicyDocumentService;
import com.example.benefit.domain.memberpolicy.service.MemberApplicationStatusReader;
import com.example.benefit.domain.memberpolicy.service.MemberPolicyListReader;
import com.example.benefit.domain.memberpolicy.service.PolicyOrigin;
import com.example.benefit.domain.memberpolicy.service.TrackedPolicy;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.favorite.FavoriteRepository;
import com.example.benefit.notification.dto.NotificationSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.TreeSet;

/**
 * 서류 준비 알림 (NTF-02, DOCUMENT_REMINDER) — 서류 체크리스트가 미완료이고 마감 D-5.
 * 대상: 관심 정책 + 신청 중(APPLYING) 정책. 마감 5일 전 10:00 이후 한 번(마감일이 바뀌면 새 마감 기준으로 한 번 더).
 * 알림 설정 documentReminder가 켜져 있고, 수신 동의·'추가 마감·서류' 분류가 켜져 있어야 한다.
 * 필요한 서류가 없거나(준비율 total 0) 다 체크했으면 보내지 않는다.
 */
@Component
public class DocumentReminderDispatcher {

    static final int DAYS_BEFORE = 5;
    static final LocalTime SEND_TIME = LocalTime.of(10, 0);
    private static final Logger log = LoggerFactory.getLogger(DocumentReminderDispatcher.class);
    private static final DateTimeFormatter DEADLINE_TEXT = DateTimeFormatter.ofPattern("M월 d일 HH:mm");

    private final FavoriteRepository favoriteRepository;
    private final MemberApplicationStatusReader applicationReader;
    private final MemberPolicyListReader memberPolicyListReader;
    private final PolicyRepository policyRepository;
    private final PolicyDocumentService policyDocumentService;
    private final NotificationSettingService settingService;
    private final NotificationDispatcher dispatcher;
    private final TransactionTemplate transactionTemplate;

    public DocumentReminderDispatcher(FavoriteRepository favoriteRepository,
                                      MemberApplicationStatusReader applicationReader,
                                      MemberPolicyListReader memberPolicyListReader, PolicyRepository policyRepository,
                                      PolicyDocumentService policyDocumentService,
                                      NotificationSettingService settingService, NotificationDispatcher dispatcher,
                                      TransactionTemplate transactionTemplate) {
        this.favoriteRepository = favoriteRepository;
        this.applicationReader = applicationReader;
        this.memberPolicyListReader = memberPolicyListReader;
        this.policyRepository = policyRepository;
        this.policyDocumentService = policyDocumentService;
        this.settingService = settingService;
        this.dispatcher = dispatcher;
        this.transactionTemplate = transactionTemplate;
    }

    /** 새로 넣은 알림 개수. 10:00 전이면 아무것도 하지 않는다. */
    public int dispatch(OffsetDateTime now) {
        OffsetDateTime kstNow = KstTime.of(now);
        if (kstNow.toLocalTime().isBefore(SEND_TIME)) {
            return 0;
        }
        Set<Long> members = new TreeSet<>(favoriteRepository.findMemberIds());
        members.addAll(applicationReader.findMemberIds(MemberApplicationStatusReader.APPLYING));
        int sent = 0;
        for (Long memberId : members) {
            try {
                Integer count = transactionTemplate.execute(status -> dispatchMember(memberId, kstNow.toLocalDate()));
                sent += count == null ? 0 : count;
            } catch (RuntimeException e) {
                log.warn("Document reminder failed memberId={}", memberId, e);
            }
        }
        if (sent > 0) {
            log.info("Document reminders dispatched count={}", sent);
        }
        return sent;
    }

    private int dispatchMember(Long memberId, LocalDate today) {
        NotificationSettings settings = settingService.get(memberId);
        if (!settings.documentReminder() || !settingService.isEnabled(memberId, NotificationType.DOCUMENT_REMINDER)) {
            return 0;
        }
        Set<Long> policyIds = new LinkedHashSet<>(memberPolicyListReader.favoritePolicyIds(memberId));
        memberPolicyListReader.trackedPolicies(memberId).stream()
                .filter(tracked -> tracked.origin() == PolicyOrigin.APPLYING)
                .map(TrackedPolicy::policyId)
                .forEach(policyIds::add);
        if (policyIds.isEmpty()) {
            return 0;
        }
        int sent = 0;
        for (Policy policy : policyRepository.findByIdIn(policyIds)) {
            if (policy.isApplyAlwaysOpen() || policy.getApplyEndAt() == null
                    || !policy.getApplyEndAt().toLocalDate().minusDays(DAYS_BEFORE).equals(today)) {
                continue;
            }
            Readiness readiness = readiness(policy.getId(), memberId);
            if (readiness == null || readiness.total() == 0 || readiness.checked() >= readiness.total()) {
                continue;
            }
            int remaining = readiness.total() - readiness.checked();
            if (dispatcher.sendOnce(memberId,
                    "DOCUMENT_REMINDER:" + policy.getId() + ":" + policy.getApplyEndAt().toLocalDate(),
                    NotificationType.DOCUMENT_REMINDER, "서류를 준비해 주세요",
                    policy.getName() + " 마감(" + policy.getApplyEndAt().format(DEADLINE_TEXT) + ")까지 5일 남았어요. "
                            + "아직 준비하지 않은 서류가 " + remaining + "개 있어요", policy.getId())) {
                sent++;
            }
        }
        return sent;
    }

    private Readiness readiness(Long policyId, Long memberId) {
        try {
            PolicyDocumentChecklistResponse checklist = policyDocumentService.getChecklist(policyId, memberId);
            return checklist == null ? null : checklist.readiness();
        } catch (RuntimeException e) {
            log.warn("Document checklist unavailable policyId={} memberId={}", policyId, memberId, e);
            return null;
        }
    }
}
