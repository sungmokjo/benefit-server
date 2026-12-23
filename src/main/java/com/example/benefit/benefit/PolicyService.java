package com.example.benefit.benefit;

import com.example.benefit.benefit.dto.PolicyDetailResponse;
import com.example.benefit.benefit.dto.PolicySearchQuery;
import com.example.benefit.common.dto.ApplyPeriod;
import com.example.benefit.common.dto.PolicyCard;
import com.example.benefit.common.enums.Segment;
import com.example.benefit.common.time.ApplyEnd;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.List;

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

    public PolicyService(PolicyRepository policyRepository) {
        this.policyRepository = policyRepository;
    }

    /**
     * API-035: 정책 상세. memberId가 있으면 내 판정을 함께 준다(없으면 null).
     * 없는 정책이면 404(POLICY_NOT_FOUND).
     */
    public PolicyDetailResponse getDetail(Long policyId, Long memberId) {
        Policy policy = policyRepository.getById(policyId); // 없으면 POLICY_NOT_FOUND(404)
        PolicyCard card = toCard(policy, KstTime.today());
        // TODO: description(AI 설명)·reasons(판정 근거 ELG-01)·applyUrl( APG-01) 연동
        return new PolicyDetailResponse(card, null, List.of(), null, DISCLAIMER);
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
     * category·regionCode·segment 필터는 정책에 해당 컬럼/매핑이 생기면 적용한다(현재 미적용).
     */
    public List<PolicyCard> search(PolicySearchQuery query, Long memberId, PolicySort sort, int page, int size) {
        String region = normalizeRegion(query.regionCode());
        List<Policy> matched = policyRepository.search(
                normalizeKeyword(query.keyword()), query.policyType(),
                region, regionLike(region), regionParent(region));
        LocalDateTime now = KstTime.now().toLocalDateTime();
        LocalDate today = now.toLocalDate();
        return matched.stream()
                .sorted(order(sort, now))
                .skip((long) Math.max(page, 0) * size)
                .limit(size)
                .map(p -> toCard(p, today))
                .toList();
    }

    public long countSearch(PolicySearchQuery query) {
        String region = normalizeRegion(query.regionCode());
        return policyRepository.countSearch(
                normalizeKeyword(query.keyword()), query.policyType(),
                region, regionLike(region), regionParent(region));
    }

    /** 공백 제거 후 비면 null(미적용). */
    private static String normalizeRegion(String regionCode) {
        if (regionCode == null) {
            return null;
        }
        String trimmed = regionCode.strip();
        return trimmed.isEmpty() ? null : trimmed;
    }

    /** 하위 지역 포함용: {@code 코드%}. 시·도 '11'이면 '11%'(그 시도·그 안 시군구), 시군구면 자기 자신만. */
    private static String regionLike(String region) {
        return region == null ? null : region + "%";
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

    private static PolicyCard toCard(Policy policy, LocalDate today) {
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
                null,  // status: 판정 결과(ELG-01) 연동 시 채운다
                null,
                null,
                false, // isFavorite: 로그인 회원 관심 여부 연동 시 채운다
                false,
                null,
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
