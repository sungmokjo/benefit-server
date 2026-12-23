package com.example.benefit.benefit;

import com.example.benefit.benefit.dto.MyBenefitsQuery;
import com.example.benefit.common.dto.ApplyPeriod;
import com.example.benefit.common.dto.PolicyCard;
import com.example.benefit.common.dto.ReapplyGuide;
import com.example.benefit.common.enums.Category;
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
import java.util.stream.Stream;

/**
 * 맞춤 혜택 서비스 (BEN-01/ELG-02, 혜택 탐색).
 * 회원 판정 결과(user_policy_match)에서 '대상 아님'·미판정(status null)을 뺀 목록을
 * 상태 표시 순서 → 마감 임박순으로 정렬해 돌려준다. 상태 라벨·근거·dDay는 판정 요약/검색과 같은 규칙.
 * TODO(DAT-02): category·source를 채운다.
 */
@Service
@Transactional(readOnly = true)
public class BenefitService {

    static final int DEADLINE_SOON_DAYS = 7;
    /** 목록 노출 순서(요약 서비스 COUNTED와 동일, '대상 아님' 제외). */
    static final List<MatchStatus> ORDER = List.of(MatchStatus.LIKELY, MatchStatus.DUPLICATE_CHECK,
            MatchStatus.NEEDS_INFO, MatchStatus.PARTIAL, MatchStatus.UPCOMING, MatchStatus.CLOSED, MatchStatus.NOT_JUDGED);

    private final PolicyMatchRepository matchRepository;
    private final PolicyRepository policyRepository;
    private final MatchSummaries matchSummaries;
    private final FavoriteService favoriteService;

    public BenefitService(PolicyMatchRepository matchRepository, PolicyRepository policyRepository,
                          MatchSummaries matchSummaries, FavoriteService favoriteService) {
        this.matchRepository = matchRepository;
        this.policyRepository = policyRepository;
        this.matchSummaries = matchSummaries;
        this.favoriteService = favoriteService;
    }

    /** API-034: 내 맞춤 혜택 목록(판정 반영). 필터·정렬 없음(추천순). */
    public List<PolicyCard> myBenefits(Long memberId, int page, int size) {
        return myBenefits(memberId, MyBenefitsQuery.all(), BenefitSort.RECOMMENDED, page, size);
    }

    /** API-034: 내 맞춤 혜택 목록(판정 반영) — 상태·유형·분야 필터와 정렬 적용. */
    public List<PolicyCard> myBenefits(Long memberId, MyBenefitsQuery query, BenefitSort sort, int page, int size) {
        LocalDateTime now = KstTime.now().toLocalDateTime();
        List<PolicyMatch> matches = matchRepository.findByMemberId(memberId);
        Map<Long, Policy> policies = policies(matches);

        List<Long> orderedPolicyIds = included(matches, policies, query)
                .sorted(comparator(sort, policies, now))
                .map(PolicyMatch::getPolicyId)
                .skip((long) page * size)
                .limit(size)
                .toList();
        if (orderedPolicyIds.isEmpty()) {
            return List.of();
        }

        Map<Long, MatchSummaries.Summary> summaries = matchSummaries.of(memberId, orderedPolicyIds);
        Set<Long> favorites = favoriteService.favoritePolicyIds(memberId, orderedPolicyIds);
        LocalDate today = now.toLocalDate();
        return orderedPolicyIds.stream()
                .map(policyId -> toCard(policies.get(policyId), summaries.get(policyId), favorites.contains(policyId), today))
                .toList();
    }

    public long count(Long memberId) {
        return count(memberId, MyBenefitsQuery.all());
    }

    public long count(Long memberId, MyBenefitsQuery query) {
        List<PolicyMatch> matches = matchRepository.findByMemberId(memberId);
        return included(matches, policies(matches), query).count();
    }

    /** 회원 판정 결과 중 노출 대상: status가 있고 '대상 아님'이 아니며 정책이 존재. 필터 적용. */
    private static Stream<PolicyMatch> included(List<PolicyMatch> matches, Map<Long, Policy> policies,
                                                MyBenefitsQuery query) {
        return matches.stream()
                .filter(m -> m.getStatus() != null && m.getStatus() != MatchStatus.NOT_ELIGIBLE)
                .filter(m -> policies.containsKey(m.getPolicyId()))
                .filter(m -> matchesQuery(m, policies.get(m.getPolicyId()), query));
    }

    /** 필터와 맞는지. 지정하지 않은(null) 조건은 통과. */
    private static boolean matchesQuery(PolicyMatch match, Policy policy, MyBenefitsQuery query) {
        if (query.status() != null && match.getStatus() != query.status()) {
            return false;
        }
        if (query.policyType() != null && policy.getPolicyType() != query.policyType()) {
            return false;
        }
        // category: 정책 분야 컬럼(DAT-02)이 생기면 categoryOf를 채운다. 그 전까지 값이 오면 매칭 없음.
        return query.category() == null || query.category() == categoryOf(policy);
    }

    /** 정책 분야. 분야 컬럼(DAT-02) 적재 전까지 null. */
    private static Category categoryOf(Policy policy) {
        return null;
    }

    private static Comparator<PolicyMatch> comparator(BenefitSort sort, Map<Long, Policy> policies, LocalDateTime now) {
        return switch (sort) {
            case DEADLINE -> Comparator
                    .<PolicyMatch>comparingInt(m -> deadlineGroup(policies.get(m.getPolicyId()), now))
                    .thenComparingLong(m -> deadlineKey(policies.get(m.getPolicyId()), now))
                    .thenComparing(PolicyMatch::getPolicyId);
            case LATEST -> Comparator
                    .<PolicyMatch, LocalDateTime>comparing(m -> policies.get(m.getPolicyId()).getCreatedAt(),
                            Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(PolicyMatch::getPolicyId);
            case RECOMMENDED -> order(policies, now);
        };
    }

    private Map<Long, Policy> policies(List<PolicyMatch> matches) {
        List<Long> policyIds = matches.stream().map(PolicyMatch::getPolicyId).toList();
        if (policyIds.isEmpty()) {
            return Map.of();
        }
        return policyRepository.findByIdIn(policyIds).stream()
                .collect(Collectors.toMap(Policy::getId, Function.identity()));
    }

    private static Comparator<PolicyMatch> order(Map<Long, Policy> policies, LocalDateTime now) {
        return Comparator.<PolicyMatch>comparingInt(m -> ORDER.indexOf(m.getStatus()))
                .thenComparingInt(m -> deadlineGroup(policies.get(m.getPolicyId()), now))
                .thenComparingLong(m -> deadlineKey(policies.get(m.getPolicyId()), now))
                .thenComparing(PolicyMatch::getPolicyId);
    }

    /** 0: 마감 전(마감일 있음), 1: 상시·마감일 없음, 2: 마감 지남. */
    private static int deadlineGroup(Policy policy, LocalDateTime now) {
        LocalDateTime end = policy.getApplyEndAt();
        if (policy.isApplyAlwaysOpen() || end == null) {
            return 1;
        }
        return end.isBefore(now) ? 2 : 0;
    }

    /** 같은 묶음 안 순서: 마감 전은 마감 빠른 순, 마감 지남은 최근 마감 순. */
    private static long deadlineKey(Policy policy, LocalDateTime now) {
        int group = deadlineGroup(policy, now);
        if (group == 0) {
            return ChronoUnit.MINUTES.between(now, policy.getApplyEndAt());
        }
        if (group == 2) {
            return ChronoUnit.MINUTES.between(policy.getApplyEndAt(), now);
        }
        return 0;
    }

    private static PolicyCard toCard(Policy policy, MatchSummaries.Summary match, boolean favorite, LocalDate today) {
        Integer dDay = dDay(policy, today);
        return new PolicyCard(
                policy.getId(),
                policy.getName(),
                policy.getPolicyType(),
                null, // category: 정책 분야 컬럼(DAT-02) 생기면 채운다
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
                (match != null && match.status() == MatchStatus.CLOSED)
                        ? ReapplyGuide.closed(policy.getSourceUrl()) : null);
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
