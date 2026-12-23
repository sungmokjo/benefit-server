package com.example.benefit.benefit;

import com.example.benefit.benefit.dto.MyBenefitsQuery;
import com.example.benefit.common.dto.ApplyPeriod;
import com.example.benefit.common.dto.PolicyCard;
import com.example.benefit.common.dto.ReapplyGuide;
import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.time.ApplyEnd;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository.ListedRow;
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
 * 맞춤 혜택 서비스 (BEN-01/ELG-02, 혜택 탐색).
 * 회원 판정 결과(user_policy_match)에서 '대상 아님'과 조건이 없어 판정하지 못한 정책(NOT_JUDGED)을 뺀 목록을
 * 상태 표시 순서 → 마감 임박순으로 정렬해 돌려준다. 상태 라벨·근거·dDay는 판정 요약/검색과 같은 규칙.
 * TODO(DAT-02): source를 채운다.
 */
@Service
@Transactional(readOnly = true)
public class BenefitService {

    static final int DEADLINE_SOON_DAYS = 7;
    /** 상태를 고르지 않았을 때 넣는 상태와 노출 순서(요약 서비스 COUNTED와 동일, '대상 아님' 제외). */
    static final List<MatchStatus> ORDER = List.of(MatchStatus.LIKELY, MatchStatus.DUPLICATE_CHECK,
            MatchStatus.NEEDS_INFO, MatchStatus.PARTIAL, MatchStatus.UPCOMING, MatchStatus.CLOSED);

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
        List<Long> orderedPolicyIds = matchRepository
                .findListedRows(memberId, statuses(query), query.policyType(), query.category()).stream()
                .sorted(comparator(sort, now))
                .map(ListedRow::policyId)
                .skip((long) page * size)
                .limit(size)
                .toList();
        if (orderedPolicyIds.isEmpty()) {
            return List.of();
        }

        Map<Long, Policy> policies = policyRepository.findByIdIn(orderedPolicyIds).stream()
                .collect(Collectors.toMap(Policy::getId, Function.identity()));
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
        return matchRepository.countListed(memberId, statuses(query), query.policyType(), query.category());
    }

    /** 목록에 넣을 상태. '대상 아님'은 골라도 주지 않고, 판정하지 못한 정책은 골랐을 때만 준다. */
    private static List<MatchStatus> statuses(MyBenefitsQuery query) {
        if (query.status() == null) {
            return ORDER;
        }
        return query.status() == MatchStatus.NOT_ELIGIBLE ? List.of() : List.of(query.status());
    }

    private static Comparator<ListedRow> comparator(BenefitSort sort, LocalDateTime now) {
        Comparator<ListedRow> byDeadline = Comparator.<ListedRow>comparingInt(row -> deadlineGroup(row, now))
                .thenComparingLong(row -> deadlineKey(row, now))
                .thenComparing(ListedRow::policyId);
        return switch (sort) {
            case DEADLINE -> byDeadline;
            case LATEST -> Comparator.comparing(ListedRow::createdAt, Comparator.nullsLast(Comparator.reverseOrder()))
                    .thenComparing(ListedRow::policyId);
            case RECOMMENDED -> Comparator.<ListedRow>comparingInt(row -> ORDER.indexOf(row.status()))
                    .thenComparing(byDeadline);
        };
    }

    /** 0: 마감 전(마감일 있음), 1: 상시·마감일 없음, 2: 마감 지남. */
    private static int deadlineGroup(ListedRow row, LocalDateTime now) {
        LocalDateTime end = row.applyEndAt();
        if (row.applyAlwaysOpen() || end == null) {
            return 1;
        }
        return end.isBefore(now) ? 2 : 0;
    }

    /** 같은 묶음 안 순서: 마감 전은 마감 빠른 순, 마감 지남은 최근 마감 순. */
    private static long deadlineKey(ListedRow row, LocalDateTime now) {
        int group = deadlineGroup(row, now);
        if (group == 0) {
            return ChronoUnit.MINUTES.between(now, row.applyEndAt());
        }
        if (group == 2) {
            return ChronoUnit.MINUTES.between(row.applyEndAt(), now);
        }
        return 0;
    }

    private static PolicyCard toCard(Policy policy, MatchSummaries.Summary match, boolean favorite, LocalDate today) {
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
