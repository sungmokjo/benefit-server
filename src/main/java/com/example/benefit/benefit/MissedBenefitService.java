package com.example.benefit.benefit;

import com.example.benefit.benefit.dto.MissedBenefitsResponse;
import com.example.benefit.common.dto.ApplyPeriod;
import com.example.benefit.common.dto.PolicyCard;
import com.example.benefit.common.dto.ReapplyGuide;
import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.time.ApplyEnd;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.eligibility.entity.PolicyMatch;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.favorite.MatchSummaries;
import com.example.benefit.favorite.FavoriteService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 놓친 혜택·모집 예정 서비스 (MIS-01, 혜택 탐색).
 * 회원 판정 결과(user_policy_match)에서 신청 기간이 지난(CLOSED) 정책을 missed로, 모집 예정(UPCOMING)을
 * upcoming으로 돌려준다. missed는 최근 마감 순, upcoming은 모집 시작 빠른 순.
 * 카드 조립은 맞춤 혜택 목록과 같은 규칙(상태 라벨·근거·dDay·관심 여부).
 */
@Service
@Transactional(readOnly = true)
public class MissedBenefitService {

    static final int DEADLINE_SOON_DAYS = 7;

    private final PolicyMatchRepository matchRepository;
    private final PolicyRepository policyRepository;
    private final MatchSummaries matchSummaries;
    private final FavoriteService favoriteService;

    public MissedBenefitService(PolicyMatchRepository matchRepository, PolicyRepository policyRepository,
                                MatchSummaries matchSummaries, FavoriteService favoriteService) {
        this.matchRepository = matchRepository;
        this.policyRepository = policyRepository;
        this.matchSummaries = matchSummaries;
        this.favoriteService = favoriteService;
    }

    /** API-037: 놓친 혜택(마감 지남)·모집 예정 정책. */
    public MissedBenefitsResponse getMissedBenefits(Long memberId) {
        List<PolicyMatch> matches = matchRepository.findByMemberIdAndStatusIn(memberId,
                List.of(MatchStatus.CLOSED, MatchStatus.UPCOMING));
        Map<Long, Policy> policies = policies(matches);
        LocalDate today = KstTime.now().toLocalDateTime().toLocalDate();

        List<PolicyCard> missed = cards(matches, policies, MatchStatus.CLOSED,
                // 최근에 마감한 순(마감일 늦은 순).
                Comparator.comparing((Policy p) -> p.getApplyEndAt(),
                        Comparator.nullsLast(Comparator.reverseOrder())), memberId, today, true);
        List<PolicyCard> upcoming = cards(matches, policies, MatchStatus.UPCOMING,
                // 모집 시작 빠른 순.
                Comparator.comparing((Policy p) -> p.getApplyStartAt(),
                        Comparator.nullsLast(Comparator.naturalOrder())), memberId, today, false);
        return new MissedBenefitsResponse(missed, upcoming);
    }

    private List<PolicyCard> cards(List<PolicyMatch> matches, Map<Long, Policy> policies, MatchStatus status,
                                   Comparator<Policy> order, Long memberId, LocalDate today, boolean closed) {
        List<Long> policyIds = matches.stream()
                .filter(m -> m.getStatus() == status)
                .map(PolicyMatch::getPolicyId)
                .filter(policies::containsKey)
                .sorted(Comparator.comparing((Long id) -> policies.get(id), order)
                        .thenComparing(Comparator.<Long>naturalOrder()))
                .toList();
        if (policyIds.isEmpty()) {
            return List.of();
        }
        Map<Long, MatchSummaries.Summary> summaries = matchSummaries.of(memberId, policyIds);
        Set<Long> favorites = favoriteService.favoritePolicyIds(memberId, policyIds);
        return policyIds.stream()
                .map(id -> toCard(policies.get(id), summaries.get(id), favorites.contains(id), today, closed))
                .toList();
    }

    private Map<Long, Policy> policies(List<PolicyMatch> matches) {
        List<Long> policyIds = matches.stream().map(PolicyMatch::getPolicyId).toList();
        if (policyIds.isEmpty()) {
            return Map.of();
        }
        return policyRepository.findByIdIn(policyIds).stream()
                .filter(policy -> policy.getDuplicateOf() == null)
                .collect(Collectors.toMap(Policy::getId, Function.identity()));
    }

    private static PolicyCard toCard(Policy policy, MatchSummaries.Summary match, boolean favorite, LocalDate today,
                                     boolean closed) {
        Integer dDay = dDay(policy, today);
        return new PolicyCard(
                policy.getId(),
                policy.getName(),
                policy.getPolicyType(),
                policy.getCategory(),
                policy.getOrganization(),
                policy.getAmountText(),
                policy.getSupportPeriodText(),
                new ApplyPeriod(toKst(policy.getApplyStartAt()), toKst(ApplyEnd.effective(policy.getApplyEndAt())),
                        policy.isApplyAlwaysOpen(), policy.getApplyPeriodText()),
                dDay,
                dDay != null && dDay <= DEADLINE_SOON_DAYS,
                match == null ? null : match.status(),
                match == null ? null : match.statusLabel(),
                match == null ? null : match.primaryReason(),
                favorite,
                false,
                null,
                closed ? ReapplyGuide.closed(policy.getSourceUrl()) : null);
    }

    /** 마감까지 남은 날(오늘 마감이면 0). 상시·마감일 없음·마감 지남이면 null. */
    private static Integer dDay(Policy policy, LocalDate today) {
        if (policy.isApplyAlwaysOpen() || policy.getApplyEndAt() == null) {
            return null;
        }
        long days = ChronoUnit.DAYS.between(today, policy.getApplyEndAt().toLocalDate());
        return days < 0 ? null : (int) days;
    }

    private static OffsetDateTime toKst(LocalDateTime kst) {
        return kst == null ? null : kst.atZone(KstTime.ZONE).toOffsetDateTime();
    }
}
