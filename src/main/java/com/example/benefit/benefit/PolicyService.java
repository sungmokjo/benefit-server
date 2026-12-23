package com.example.benefit.benefit;

import com.example.benefit.benefit.dto.PolicyDetailResponse;
import com.example.benefit.benefit.dto.PolicySearchQuery;
import com.example.benefit.common.dto.ApplyPeriod;
import com.example.benefit.common.dto.PolicyCard;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.time.ApplyEnd;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.collection.service.PolicyRegions;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.favorite.FavoriteService;
import com.example.benefit.favorite.FavoriteServiceImpl;
import com.example.benefit.favorite.MatchSummaries;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 정책 조회 서비스 (BEN-02, 혜택 탐색).
 * <p>정책은 수집(DAT-01)이 채우는 읽기 전용 데이터라 리포지토리에서 읽기만 한다.
 * 한 번 검색한 결과를 메모리에서 정렬·페이지로 나눈다(관심 목록과 같은 방식).
 */
@Service
@Transactional(readOnly = true)
public class PolicyService {

    static final String DISCLAIMER = "최종 지원 여부는 담당 기관 심사로 결정됩니다";
    /** 마감 D-7부터 '마감 임박'. */
    static final int DEADLINE_SOON_DAYS = 7;

    private final PolicyRepository policyRepository;
    private final FavoriteService favoriteService;
    private final MatchSummaries matchSummaries;

    public PolicyService(PolicyRepository policyRepository, FavoriteService favoriteService,
                         MatchSummaries matchSummaries) {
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
            case CLOSED -> policy.isApplyAlwaysOpen() || end == null || !end.isBefore(now);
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

    /** API-116: 대상(세그먼트)별 정책 목록. */
    public List<PolicyCard> bySegment(Segment segment, Long memberId, int page, int size) {
        // TODO: 세그먼트 매핑(SEG-01) 기준 정책 조회 — 정책에 분야 컬럼이 생겨야 한다.
        return List.of();
    }

    public long countBySegment(Segment segment) {
        return 0;
    }

    /**
     * API-036: 전체 정책 검색(공개). keyword는 이름·기관·지원 내용·대상에서 공백 무시하고 찾는다.
     * category·policyType·regionCode 필터는 리포지토리에서 건다.
     * segment만 아직 정책에 매핑(SEG-01)이 없어 거를 수 없으므로, 오면 빈 결과를 준다
     * (걸러진 척 전체를 돌려주면 홈의 대상별 수가 틀리게 나오므로).
     */
    public List<PolicyCard> search(PolicySearchQuery query, Long memberId, PolicySort sort, int page, int size) {
        if (query.segment() != null) {
            return List.of();
        }
        String region = normalizeRegion(query.regionCode());
        List<Policy> matched = policyRepository.search(
                normalizeKeyword(query.keyword()), query.policyType(), query.category(),
                regionCity(region), regionLike(region), regionParent(region));
        LocalDateTime now = KstTime.now().toLocalDateTime();
        LocalDate today = now.toLocalDate();
        List<Policy> paged = matched.stream()
                .sorted(order(sort, now))
                .skip((long) Math.max(page, 0) * size)
                .limit(size)
                .toList();
        // 화면에 보여줄 정책만 관심 여부 조회(비로그인이면 빈 값).
        Set<Long> favorites = favoriteService.favoritePolicyIds(
                memberId, paged.stream().map(Policy::getId).toList());
        return paged.stream()
                .map(p -> toCard(p, today, favorites.contains(p.getId()), null))
                .toList();
    }

    public long countSearch(PolicySearchQuery query) {
        if (query.segment() != null) {
            return 0;
        }
        String region = normalizeRegion(query.regionCode());
        return policyRepository.countSearch(
                normalizeKeyword(query.keyword()), query.policyType(), query.category(),
                regionCity(region), regionLike(region), regionParent(region));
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

    /** 구면 그 구가 있는 시(장안구 '41111' → 수원시 '41110'), 아니면 자기 자신. 수원시 전체 정책이 장안구에서도 나오게 한다. */
    private static String regionCity(String region) {
        return region == null ? null : PolicyRegions.cityOf(region);
    }

    /** 하위 지역 포함용: {@code 코드%}. 시·도 '11'이면 '11%'(그 시도·그 안 시군구), 구가 있는 시는 그 구까지, 나머지 시군구면 자기 자신만. */
    private static String regionLike(String region) {
        return region == null ? null : PolicyRegions.prefixOf(region) + "%";
    }

    /** 상위 시·도(앞 2자리). 시·도 코드면 자기 자신. 시군구 '11680'이면 '11'(상위 시도 전역 정책 포함). */
    private static String regionParent(String region) {
        return region == null ? null : (region.length() > 2 ? region.substring(0, 2) : region);
    }

    /** 공백 제거·소문자화 후 LIKE 와일드카드를 escape(!)하고 {@code %...%}로 감싼다. 비면 null(미적용). */
    private static String normalizeKeyword(String keyword) {
        if (keyword == null) {
            return null;
        }
        String stripped = keyword.replaceAll("\\s+", "").toLowerCase();
        if (stripped.isEmpty()) {
            return null;
        }
        String escaped = stripped
                .replace("!", "!!")
                .replace("%", "!%")
                .replace("_", "!_");
        return "%" + escaped + "%";
    }

    private static Comparator<Policy> order(PolicySort sort, LocalDateTime now) {
        if (sort == PolicySort.DEADLINE) {
            return Comparator.<Policy>comparingInt(p -> deadlineGroup(p, now))
                    .thenComparingLong(p -> deadlineKey(p, now))
                    .thenComparing(Policy::getId, Comparator.reverseOrder());
        }
        // LATEST(기본): 적재 늦은 순, createdAt 없으면 뒤로, 그다음 id 큰 순.
        return Comparator
                .comparing(Policy::getCreatedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(Policy::getId, Comparator.reverseOrder());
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
