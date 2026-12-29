package com.example.benefit.benefit;

import com.example.benefit.benefit.dto.PolicyDetailResponse;
import com.example.benefit.benefit.dto.PolicySearchQuery;
import com.example.benefit.common.dto.ApplyPeriod;
import com.example.benefit.common.dto.PolicyCard;
import com.example.benefit.common.enums.Category;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.time.ApplyEnd;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.collection.service.PolicyRegions;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.domain.segment.repository.SegmentCategoryRepository;
import com.example.benefit.favorite.FavoriteService;
import com.example.benefit.favorite.FavoriteServiceImpl;
import com.example.benefit.favorite.MatchSummaries;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 정책 조회 서비스 (BEN-02, 혜택 탐색).
 * <p>정책은 수집(DAT-01)이 채우는 읽기 전용 데이터라 읽기만 한다. 목록은 메모리의 검색용 정책({@link PolicySearchIndex})에서
 * 고르고 줄 세운 뒤, 보여줄 쪽의 정책만 DB에서 읽어 카드로 만든다.
 */
@Service
@Transactional(readOnly = true)
public class PolicyService {

    static final String DISCLAIMER = "최종 지원 여부는 담당 기관 심사로 결정됩니다";
    /** 마감 D-7부터 '마감 임박'. */
    static final int DEADLINE_SOON_DAYS = 7;

    private final PolicyRepository policyRepository;
    private final PolicySearchIndex searchIndex;
    private final FavoriteService favoriteService;
    private final MatchSummaries matchSummaries;
    private final SegmentCategoryRepository segmentCategoryRepository;

    public PolicyService(PolicyRepository policyRepository, PolicySearchIndex searchIndex, FavoriteService favoriteService,
                         MatchSummaries matchSummaries, SegmentCategoryRepository segmentCategoryRepository) {
        this.searchIndex = searchIndex;
        this.segmentCategoryRepository = segmentCategoryRepository;
        this.policyRepository = policyRepository;
        this.matchSummaries = matchSummaries;
        this.favoriteService = favoriteService;
    }

    /**
     * API-035: 정책 상세. memberId가 있으면 내 판정·관심 여부를 함께 준다(없으면 null·false).
     * 조건별 판정 근거는 자격 판정 API가, 연결을 확인한 신청 링크는 신청 안내 API가 준다.
     * 없는 정책이면 404(POLICY_NOT_FOUND).
     */
    public PolicyDetailResponse getDetail(Long policyId, Long memberId) {
        Policy policy = policyRepository.getById(policyId); // 없으면 POLICY_NOT_FOUND(404)
        boolean favorite = favoriteService.favoritePolicyIds(memberId, List.of(policyId)).contains(policyId);
        MatchSummaries.Summary match = memberId == null
                ? null : matchSummaries.of(memberId, List.of(policyId)).get(policyId);
        LocalDateTime now = KstTime.now().toLocalDateTime();
        PolicyCard card = toCard(policy, now.toLocalDate(), favorite,
                match == null || isOutdated(match.status(), policy, now) ? null : match);
        return new PolicyDetailResponse(card, description(policy), List.of(), null, DISCLAIMER);
    }

    /**
     * 저장한 판정이 지금 신청 기간과 맞지 않는지. 판정은 하루에 한 번 새로 고치므로 그사이 신청이 시작됐거나 기간이 바뀌었을 수 있다.
     * 화면은 '모집 예정'·'신청 기간 종료'면 신청을 막으므로, 맞지 않으면 주지 않는다(지금 판정은 자격 판정 API가 준다).
     */
    private static boolean isOutdated(MatchStatus status, Policy policy, LocalDateTime now) {
        LocalDateTime start = policy.getApplyStartAt();
        LocalDateTime end = ApplyEnd.effective(policy.getApplyEndAt());
        return switch (status) {
            case UPCOMING -> policy.isApplyAlwaysOpen() || start == null || !start.isAfter(now);
            case CLOSED -> !policy.isClosedWithoutDate()
                    && (policy.isApplyAlwaysOpen() || end == null || !end.isBefore(now));
            default -> false;
        };
    }

    /** 원문의 지원 대상·선정 기준·지원 내용을 제목을 붙여 잇는다. 셋 다 없으면 null. */
    private static String description(Policy policy) {
        String text = Stream.of(
                        section("지원 대상", policy.getTargetText()),
                        section("선정 기준", policy.getSelectionCriteria()),
                        section("지원 내용", policy.getSupportContent()))
                .filter(Objects::nonNull)
                .collect(Collectors.joining("\n\n"));
        return text.isEmpty() ? null : text;
    }

    private static String section(String title, String text) {
        return text == null || text.isBlank() ? null : "[" + title + "]\n" + text.strip();
    }

    /**
     * API-116: 대상(세그먼트)별 정책 목록. 그 대상을 직접 말하는 정책, 신청할 수 있는 정책,
     * 대상별 분야 우선순위, 최신 순으로 준다.
     */
    public List<PolicyCard> bySegment(Segment segment, Long memberId, int page, int size) {
        LocalDateTime now = KstTime.now().toLocalDateTime();
        List<Category> priority = categories(null, segment);
        Comparator<SearchablePolicy> order = mentionedFirst(segment)
                .thenComparing(p -> deadlineGroup(p, now) == 2)
                .thenComparingInt(p -> priority.indexOf(p.category()))
                .thenComparing(PolicySearchIndex.LATEST);
        return cards(matching(ofSegment(segment)), order, memberId, now.toLocalDate(), page, size);
    }

    public long countBySegment(Segment segment) {
        return countSearch(ofSegment(segment));
    }

    /**
     * API-036: 전체 정책 검색(공개). keyword는 이름·기관·지원 내용·대상에서 공백 무시하고 찾는다.
     * 정책에는 대상 정보가 없어 segment는 대상별 분야(SEG-01)로 거르고, 그 대상을 직접 말하는 정책을 앞에 둔다.
     * 로그인하면 내 판정과 관심 여부를 함께 준다. nameOnly면 이름에서만 찾고 sort 대신 이름이 가까운 순서로 준다.
     */
    public List<PolicyCard> search(PolicySearchQuery query, Long memberId, PolicySort sort, int page, int size) {
        LocalDateTime now = KstTime.now().toLocalDateTime();
        Comparator<SearchablePolicy> order = order(sort, now);
        if (query.nameOnly() && hasKeyword(query)) {
            order = PolicyNameKeyword.of(query.keyword()).map(PolicyService::closestNameFirst).orElse(order);
        } else if (query.segment() != null) {
            order = mentionedFirst(query.segment()).thenComparing(order);
        }
        return cards(matching(query), order, memberId, now.toLocalDate(), page, size);
    }

    public long countSearch(PolicySearchQuery query) {
        return matching(query).count();
    }

    /** 신청을 받고 있고 7일 안에 마감하는 정책(홈). 마감 빠른 순. */
    public List<PolicyCard> closingSoon(int size) {
        LocalDateTime now = KstTime.now().toLocalDateTime();
        LocalDate today = now.toLocalDate();
        return policyRepository.findClosing(now, today.atStartOfDay(),
                        today.plusDays(DEADLINE_SOON_DAYS + 1L).atStartOfDay(), Limit.of(size)).stream()
                .map(p -> toCard(p, today, false, null))
                .toList();
    }

    /** 조건에 맞는 정책(최신 등록순). 고르지 않은 조건은 보지 않는다. */
    private Stream<SearchablePolicy> matching(PolicySearchQuery query) {
        Stream<SearchablePolicy> policies = searchIndex.policies().stream();
        if (query.policyType() != null) {
            policies = policies.filter(p -> p.policyType() == query.policyType());
        }
        List<Category> categories = categories(query.category(), query.segment());
        if (categories != null) {
            policies = policies.filter(p -> p.category() != null && categories.contains(p.category()));
        }
        String region = normalizeRegion(query.regionCode());
        if (region != null) {
            String city = PolicyRegions.cityOf(region);
            String prefix = PolicyRegions.prefixOf(region);
            String sido = region.length() > 2 ? region.substring(0, 2) : region;
            policies = policies.filter(p -> p.covers(city, prefix, sido));
        }
        if (!hasKeyword(query)) {
            return policies;
        }
        if (query.nameOnly()) {
            // 기호뿐인 말로는 아무 이름도 찾지 않는다
            Predicate<SearchablePolicy> named = PolicyNameKeyword.of(query.keyword())
                    .<Predicate<SearchablePolicy>>map(name -> name::matches).orElse(policy -> false);
            return policies.filter(named);
        }
        String keyword = SearchablePolicy.normalize(query.keyword());
        return policies.filter(p -> p.text().contains(keyword));
    }

    private static boolean hasKeyword(PolicySearchQuery query) {
        return query.keyword() != null && !SearchablePolicy.normalize(query.keyword()).isEmpty();
    }

    /** 이름이 가까운 순. 똑같이 가까우면 전국 정책, 이름이 짧은 정책, 최신 등록순. */
    private static Comparator<SearchablePolicy> closestNameFirst(PolicyNameKeyword keyword) {
        return Comparator.comparingInt(keyword::closeness)
                .thenComparing(p -> !p.regions().isEmpty())
                .thenComparingInt(p -> p.names().getFirst().length())
                .thenComparing(PolicySearchIndex.LATEST);
    }

    /** 정렬한 뒤 보여줄 쪽만 카드로 만든다. 정책 내용과 판정·관심 여부도 그 쪽의 정책만 조회한다(비로그인이면 판정·관심은 빈 값). */
    private List<PolicyCard> cards(Stream<SearchablePolicy> matched, Comparator<SearchablePolicy> order, Long memberId,
                                   LocalDate today, int page, int size) {
        List<Long> ids = matched
                .sorted(order)
                .skip((long) Math.max(page, 0) * size)
                .limit(size)
                .map(SearchablePolicy::id)
                .toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, Policy> policies = policyRepository.findByIdIn(ids).stream()
                .collect(Collectors.toMap(Policy::getId, Function.identity()));
        Set<Long> favorites = favoriteService.favoritePolicyIds(memberId, ids);
        Map<Long, MatchSummaries.Summary> matches = memberId == null ? Map.of() : matchSummaries.of(memberId, ids);
        return ids.stream()
                .map(policies::get)
                .filter(Objects::nonNull) // 목록을 읽은 뒤 지워진 정책
                .map(p -> toCard(p, today, favorites.contains(p.getId()), matches.get(p.getId())))
                .toList();
    }

    private static PolicySearchQuery ofSegment(Segment segment) {
        return new PolicySearchQuery(null, null, null, null, segment);
    }

    /**
     * 거를 분야(우선순위 순). 분야도 대상도 고르지 않았으면 null(거르지 않음).
     * 대상에 매핑된 분야가 없으면(기본) 빈 목록이라 결과도 비운다. 걸러진 척 전체를 주면 수가 틀리게 나온다.
     */
    private List<Category> categories(Category category, Segment segment) {
        if (segment == null) {
            return category == null ? null : List.of(category);
        }
        List<Category> ofSegment = segmentCategoryRepository.findAll().getOrDefault(segment, List.of());
        return category == null ? ofSegment : ofSegment.stream().filter(c -> c == category).toList();
    }

    /** 그 대상을 직접 말하는 정책이 앞. */
    private static Comparator<SearchablePolicy> mentionedFirst(Segment segment) {
        return Comparator.comparing(p -> p.mentioned().contains(segment), Comparator.reverseOrder());
    }

    /** 공백 제거 후 비면 null(미적용). 옛 코드(광주 29·전남 46 등)는 지금 코드로 바꾼다. 모르는 코드는 그대로 둔다(전국 정책만 나온다). */
    private static String normalizeRegion(String regionCode) {
        if (regionCode == null) {
            return null;
        }
        String trimmed = regionCode.strip();
        if (trimmed.isEmpty()) {
            return null;
        }
        String current = PolicyRegions.normalize(trimmed);
        return current == null ? trimmed : current;
    }

    private static Comparator<SearchablePolicy> order(PolicySort sort, LocalDateTime now) {
        if (sort == PolicySort.DEADLINE) {
            return Comparator.<SearchablePolicy>comparingInt(p -> deadlineGroup(p, now))
                    .thenComparingLong(p -> deadlineKey(p, now))
                    .thenComparing(SearchablePolicy::id, Comparator.reverseOrder());
        }
        return PolicySearchIndex.LATEST;
    }

    /** 0: 마감 전(마감일 있음), 1: 상시·마감일 없음, 2: 마감 지남. */
    private static int deadlineGroup(SearchablePolicy policy, LocalDateTime now) {
        LocalDateTime end = policy.applyEndAt();
        if (policy.applyAlwaysOpen() || end == null) {
            return 1;
        }
        return end.isBefore(now) ? 2 : 0;
    }

    /** 같은 묶음 안 순서: 마감 전은 마감 빠른 순, 마감 지남은 최근 마감 순. */
    private static long deadlineKey(SearchablePolicy policy, LocalDateTime now) {
        int group = deadlineGroup(policy, now);
        if (group == 0) {
            return ChronoUnit.MINUTES.between(now, policy.applyEndAt());
        }
        if (group == 2) {
            return ChronoUnit.MINUTES.between(policy.applyEndAt(), now);
        }
        return 0;
    }

    private static PolicyCard toCard(Policy policy, LocalDate today, boolean isFavorite,
                                     MatchSummaries.Summary match) {
        Integer dDay = dDay(policy, today);
        return new PolicyCard(
                policy.getId(),
                policy.getName(),
                policy.getPolicyType(),
                policy.getCategory(), // category(#50): 수집이 원천 분야·정책명으로 정한다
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
                isFavorite,
                false,
                FavoriteServiceImpl.sourceInfo(policy),
                null);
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
