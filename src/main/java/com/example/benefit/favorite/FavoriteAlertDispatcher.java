package com.example.benefit.favorite;

import com.example.benefit.common.enums.NotificationType;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.favorite.dto.FavoriteSaveResponse;
import com.example.benefit.notification.NotificationDispatcher;
import com.example.benefit.notification.NotificationSettingService;
import com.example.benefit.notification.dto.NotificationSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 관심 정책 알림을 알림함에 기록한다 (NTF-01·02, API-049에서 예약된다고 알려 준 알림).
 * - 신청 시작·마감 D-n: {@link FavoriteAlertPlanner}와 같은 규칙(당일 10:00). 오늘 보낼 시각이 지났고 아직 안 보낸 것만.
 * - 내용 변경(POLICY_CHANGED): 저장 후 정책 원문이 바뀌었으면 바뀐 시각마다 한 번.
 * 알림 수신 동의·분류 설정을 따르고, 같은 알림은 {@link NotificationDispatcher}가 한 번만 넣는다.
 * TODO(판정·서류 기능이 생기면): NEW_MATCH·DOCUMENT_REMINDER·RESULT_ANNOUNCEMENT·REAPPLY와 신규 정책 묶음(newPolicyDigest).
 */
@Component
public class FavoriteAlertDispatcher {

    static final int PAGE_SIZE = 500;
    private static final Logger log = LoggerFactory.getLogger(FavoriteAlertDispatcher.class);
    private static final DateTimeFormatter DEADLINE_TEXT = DateTimeFormatter.ofPattern("M월 d일 HH:mm");

    private final FavoriteRepository favoriteRepository;
    private final PolicyRepository policyRepository;
    private final NotificationSettingService settingService;
    private final NotificationDispatcher dispatcher;
    private final TransactionTemplate transactionTemplate;

    public FavoriteAlertDispatcher(FavoriteRepository favoriteRepository, PolicyRepository policyRepository,
                                   NotificationSettingService settingService, NotificationDispatcher dispatcher,
                                   TransactionTemplate transactionTemplate) {
        this.favoriteRepository = favoriteRepository;
        this.policyRepository = policyRepository;
        this.settingService = settingService;
        this.dispatcher = dispatcher;
        this.transactionTemplate = transactionTemplate;
    }

    /** now(한국 시간) 기준으로 보낼 알림을 기록하고, 새로 넣은 개수를 돌려준다. 관심 정책을 500개씩 나눠 처리한다. */
    public int dispatch(OffsetDateTime now) {
        OffsetDateTime kstNow = KstTime.of(now);
        int sent = 0;
        int page = 0;
        PageResult result;
        do {
            int current = page++;
            result = transactionTemplate.execute(status -> dispatchPage(current, kstNow));
            sent += result == null ? 0 : result.sent();
        } while (result != null && result.hasNext());
        if (sent > 0) {
            log.info("Favorite alerts dispatched count={}", sent);
        }
        return sent;
    }

    private record PageResult(int sent, boolean hasNext) {
    }

    private PageResult dispatchPage(int page, OffsetDateTime now) {
        Page<FavoriteEntity> favorites = favoriteRepository.findAll(PageRequest.of(page, PAGE_SIZE, Sort.by("id")));
        Map<Long, Policy> policies = policyRepository.findByIdIn(
                        favorites.getContent().stream().map(FavoriteEntity::getPolicyId).toList()).stream()
                .collect(Collectors.toMap(Policy::getId, Function.identity()));
        Map<Long, NotificationSettings> settings = new HashMap<>();
        int sent = 0;
        for (FavoriteEntity favorite : favorites) {
            Policy policy = policies.get(favorite.getPolicyId());
            if (policy == null) {
                continue;
            }
            NotificationSettings s = settings.computeIfAbsent(favorite.getMemberId(), settingService::get);
            sent += scheduleAlerts(favorite, policy, s, now);
            sent += changeAlert(favorite, policy, s);
        }
        return new PageResult(sent, favorites.hasNext());
    }

    private int scheduleAlerts(FavoriteEntity favorite, Policy policy, NotificationSettings settings,
                               OffsetDateTime now) {
        LocalDate today = now.toLocalDate();
        // 오늘 0시 직전을 기준으로 계산해야 오늘 10:00 알림도 '앞으로 보낼 알림'에 들어온다
        OffsetDateTime startOfToday = today.atStartOfDay(KstTime.ZONE).toOffsetDateTime().minusSeconds(1);
        FavoriteAlertPlanner.Plan plan = FavoriteAlertPlanner.plan(policy.getApplyStartAt(), policy.getApplyEndAt(),
                policy.isApplyAlwaysOpen(), settings, startOfToday);
        int sent = 0;
        for (FavoriteSaveResponse.ScheduledAlert alert : plan.alerts()) {
            if (!alert.sendAt().toLocalDate().equals(today) || alert.sendAt().isAfter(now)) {
                continue;
            }
            boolean added = alert.type() == NotificationType.APPLY_START
                    ? dispatcher.sendOnce(favorite.getMemberId(),
                            "APPLY_START:" + policy.getId() + ":" + policy.getApplyStartAt().toLocalDate(),
                            NotificationType.APPLY_START, "신청이 시작됐어요",
                            policy.getName() + " 신청이 오늘 시작돼요", policy.getId())
                    : dispatcher.sendOnce(favorite.getMemberId(),
                            "DEADLINE:" + policy.getId() + ":" + policy.getApplyEndAt().toLocalDate() + ":" + alert.offsetDays(),
                            NotificationType.DEADLINE, "마감 D-" + alert.offsetDays(),
                            policy.getName() + " 신청 마감이 " + alert.offsetDays() + "일 남았어요 ("
                                    + policy.getApplyEndAt().format(DEADLINE_TEXT) + " 마감)", policy.getId());
            if (added) {
                sent++;
            }
        }
        return sent;
    }

    private int changeAlert(FavoriteEntity favorite, Policy policy, NotificationSettings settings) {
        if (!favorite.isChangedSince(policy.getUpdatedAt())
                || !settings.notificationConsent() || !settings.categories().policyChanged()) {
            return 0;
        }
        boolean added = dispatcher.sendOnce(favorite.getMemberId(),
                "POLICY_CHANGED:" + policy.getId() + ":" + policy.getUpdatedAt(),
                NotificationType.POLICY_CHANGED, "관심 정책 내용이 바뀌었어요",
                policy.getName() + " 안내 내용이 바뀌었어요. 달라진 점을 확인해 보세요", policy.getId());
        return added ? 1 : 0;
    }
}
