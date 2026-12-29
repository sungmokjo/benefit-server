package com.example.benefit.notification;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.enums.NewPolicyDigest;
import com.example.benefit.common.enums.NotificationType;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.temporal.IsoFields;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/**
 * 새 맞춤 정책 알림 (NTF-01·03, NEW_MATCH). 판정 결과가 새로 '신청 가능성 높음(LIKELY)'이 된 정책을 알린다.
 * - 회원이 처음 판정됐을 때 이미 있던 결과는 알리지 않고 '본 것'으로 기록한다(가입 직후 알림 폭탄 방지).
 * - 알림 설정 newPolicyDigest: INSTANT 정책마다(한 번에 {@value #INSTANT_MAX}개가 넘으면 하나로 묶어서), DAILY 하루 한 번 묶어서,
 *   WEEKLY 월요일에 묶어서, OFF 보내지 않음.
 * - 수신 동의·'새 맞춤 정책' 분류가 꺼져 있거나 OFF면 보내지 않고 본 것으로 기록한다(다시 켰을 때 옛 정책을 몰아 보내지 않게).
 * 같은 정책은 한 번만 알린다({@link NotificationDispatcher} 키 NEW_MATCH:{policyId}).
 */
@Component
public class NewMatchAlertDispatcher {

    static final String SEEN_PREFIX = "NEW_MATCH:";
    /** 첫 판정 결과를 '본 것'으로 기록했다는 표시. 지우면 다음 판정 결과를 첫 결과로 다룬다. */
    public static final String BASELINE_KEY = "NEW_MATCH_BASELINE";
    private static final Logger log = LoggerFactory.getLogger(NewMatchAlertDispatcher.class);
    static final String BUNDLE_PREFIX = "NEW_MATCH_BUNDLE:";
    /** 정책마다 따로 알리는 상한. 규칙을 한꺼번에 넣으면 회원마다 수십 개가 새로 맞기도 한다. */
    static final int INSTANT_MAX = 5;

    private final NewMatchReader matchReader;
    private final NotificationDispatcher dispatcher;
    private final NotificationDispatchRepository dispatchRepository;
    private final NotificationSettingService settingService;
    private final PolicyRepository policyRepository;
    private final TransactionTemplate transactionTemplate;

    public NewMatchAlertDispatcher(NewMatchReader matchReader, NotificationDispatcher dispatcher,
                                   NotificationDispatchRepository dispatchRepository,
                                   NotificationSettingService settingService, PolicyRepository policyRepository,
                                   TransactionTemplate transactionTemplate) {
        this.matchReader = matchReader;
        this.dispatcher = dispatcher;
        this.dispatchRepository = dispatchRepository;
        this.settingService = settingService;
        this.policyRepository = policyRepository;
        this.transactionTemplate = transactionTemplate;
    }

    /** 새로 넣은 알림 개수. 회원마다 따로 처리한다. */
    public int dispatch(OffsetDateTime now) {
        OffsetDateTime kstNow = KstTime.of(now);
        int sent = 0;
        for (Long memberId : matchReader.findJudgedMemberIds()) {
            try {
                Integer count = transactionTemplate.execute(status -> dispatchMember(memberId, kstNow));
                sent += count == null ? 0 : count;
            } catch (RuntimeException e) {
                log.warn("New match alert failed memberId={}", memberId, e);
            }
        }
        if (sent > 0) {
            log.info("New match alerts dispatched count={}", sent);
        }
        return sent;
    }

    private int dispatchMember(Long memberId, OffsetDateTime now) {
        // 회원 목록을 읽은 뒤 처리 정지(PRF-02)나 탈퇴로 판정 결과가 지워졌으면 건너뛴다.
        // 여기서 첫 판정 표시를 남기면, 다시 켰을 때 정지 중에 나온 정책이 모두 새 정책으로 나간다
        if (!matchReader.existsByMemberId(memberId)) {
            return 0;
        }
        Set<String> seen = Set.copyOf(dispatchRepository.findKeysByMemberIdAndPrefix(memberId, SEEN_PREFIX));
        List<Long> fresh = matchReader.findPolicyIds(memberId, MatchStatus.LIKELY).stream()
                .filter(policyId -> !seen.contains(SEEN_PREFIX + policyId))
                .toList();
        if (!dispatchRepository.existsByMemberIdAndDedupeKey(memberId, BASELINE_KEY)) {
            dispatcher.markSeen(memberId, BASELINE_KEY);
            fresh.forEach(policyId -> dispatcher.markSeen(memberId, SEEN_PREFIX + policyId));
            return 0;
        }
        if (fresh.isEmpty()) {
            return 0;
        }
        NewPolicyDigest digest = settingService.get(memberId).newPolicyDigest();
        if (digest == NewPolicyDigest.OFF || !settingService.isEnabled(memberId, NotificationType.NEW_MATCH)) {
            fresh.forEach(policyId -> dispatcher.markSeen(memberId, SEEN_PREFIX + policyId));
            return 0;
        }

        List<Policy> found = policyRepository.findByIdIn(fresh);
        // 목록에 없는 같은 정책은 알리지 않는다. 본 것으로 남겨, 나중에 대표가 되어도 새 정책으로 알리지 않는다
        found.stream().filter(p -> p.getDuplicateOf() != null)
                .forEach(p -> dispatcher.markSeen(memberId, SEEN_PREFIX + p.getId()));
        List<Policy> policies = found.stream()
                .filter(p -> p.getDuplicateOf() == null)
                .sorted(Comparator.comparing(Policy::getId))
                .toList();
        if (digest == NewPolicyDigest.INSTANT && policies.size() <= INSTANT_MAX) {
            int sent = 0;
            for (Policy p : policies) {
                if (dispatcher.sendOnce(memberId, SEEN_PREFIX + p.getId(), NotificationType.NEW_MATCH,
                        "새 맞춤 정책이 있어요", p.getName() + " — 신청 가능성이 높아요", p.getId())) {
                    sent++;
                }
            }
            return sent;
        }

        // 알린 정책은 본 것으로 남으므로, 묶음의 첫 정책 번호는 다음 묶음과 겹치지 않는다
        String digestKey = digest == NewPolicyDigest.INSTANT
                ? BUNDLE_PREFIX + policies.get(0).getId() : digestKey(digest, now.toLocalDate());
        if (digestKey == null || policies.isEmpty()) {
            return 0;
        }
        Long single = policies.size() == 1 ? policies.get(0).getId() : null;
        String body = policies.size() == 1
                ? policies.get(0).getName() + " — 신청 가능성이 높아요"
                : policies.get(0).getName() + " 외 " + (policies.size() - 1) + "개 정책의 신청 가능성이 높아요";
        boolean added = dispatcher.sendOnce(memberId, digestKey, NotificationType.NEW_MATCH,
                "새 맞춤 정책 " + policies.size() + "개", body, single);
        if (!added) {
            return 0;
        }
        fresh.forEach(policyId -> dispatcher.markSeen(memberId, SEEN_PREFIX + policyId));
        return 1;
    }

    /** 묶음 알림 키. 주간은 월요일에만(그 외 요일은 null — 보내지 않음). */
    static String digestKey(NewPolicyDigest digest, LocalDate today) {
        return switch (digest) {
            case DAILY -> "NEW_MATCH_DIGEST:" + today;
            case WEEKLY -> today.getDayOfWeek() == DayOfWeek.MONDAY
                    ? "NEW_MATCH_DIGEST:W" + today.get(IsoFields.WEEK_BASED_YEAR) + "-" + today.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
                    : null;
            default -> null;
        };
    }
}
