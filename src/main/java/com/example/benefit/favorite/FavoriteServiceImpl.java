package com.example.benefit.favorite;

import com.example.benefit.common.dto.ApplyPeriod;
import com.example.benefit.common.dto.PolicyCard;
import com.example.benefit.common.dto.ReapplyGuide;
import com.example.benefit.common.dto.SourceInfo;
import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.response.PageMeta;
import com.example.benefit.common.time.ApplyEnd;
import com.example.benefit.common.time.KstTime;
import com.example.benefit.domain.collection.service.PolicyRegions;
import com.example.benefit.domain.member.repository.MemberRepository;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.profile.service.MemberProfileReader;
import com.example.benefit.favorite.dto.FavoriteItem;
import com.example.benefit.favorite.dto.FavoriteList;
import com.example.benefit.favorite.dto.FavoriteSaveResponse;
import com.example.benefit.notification.NotificationSettingService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * {@link FavoriteService} JPA 구현체.
 * 한 회원의 관심 정책은 많지 않아 정책과 함께 읽은 뒤 메모리에서 정렬·페이지를 나눈다.
 * 카드의 status·statusLabel·primaryReason은 판정 결과(ELG-01)로 채운다. 판정 전이면 비어 있다.
 * 카드의 category·source는 수집한 정책 데이터(DAT-01·02)로, outOfRegion은 정책 대상 지역과 회원 거주 지역으로 채운다.
 * 마감된 정책에는 다른 목록과 같은 재신청 안내(reapplyGuide)를 붙인다.
 * 저장 응답의 예약 알림은 계산 결과이고, 실제 발송은 주기 작업(FavoriteAlertDispatcher)이 그때의 정책 일정으로 다시 계산한다.
 */
@Service
@Transactional
public class FavoriteServiceImpl implements FavoriteService {

    static final int DEFAULT_SIZE = 20;
    static final int MAX_SIZE = 50;
    /** 마감 D-7부터 '마감 임박'. */
    static final int DEADLINE_SOON_DAYS = 7;

    private final FavoriteRepository favoriteRepository;
    private final PolicyRepository policyRepository;
    private final NotificationSettingService settingService;
    private final MatchSummaries matchSummaries;
    private final MemberProfileReader memberProfileReader;
    private final MemberRepository memberRepository;

    public FavoriteServiceImpl(FavoriteRepository favoriteRepository, PolicyRepository policyRepository,
                               NotificationSettingService settingService, MatchSummaries matchSummaries,
                               MemberProfileReader memberProfileReader, MemberRepository memberRepository) {
        this.memberRepository = memberRepository;
        this.memberProfileReader = memberProfileReader;
        this.favoriteRepository = favoriteRepository;
        this.policyRepository = policyRepository;
        this.settingService = settingService;
        this.matchSummaries = matchSummaries;
    }

    @Override
    @Transactional(readOnly = true)
    public ListPage list(Long memberId, FavoriteSort sort, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = size <= 0 ? DEFAULT_SIZE : Math.min(size, MAX_SIZE);
        LocalDateTime now = KstTime.now().toLocalDateTime();

        List<FavoriteEntity> favorites = favoriteRepository.findByMemberId(memberId);
        Map<Long, Policy> policies = policyRepository.findByIdIn(
                        favorites.stream().map(FavoriteEntity::getPolicyId).toList()).stream()
                .collect(Collectors.toMap(Policy::getId, Function.identity()));

        Comparator<FavoriteEntity> bySavedAtDesc =
                Comparator.comparing(FavoriteEntity::getSavedAt, Comparator.reverseOrder());
        Comparator<FavoriteEntity> order = (sort == FavoriteSort.SAVED_AT)
                ? bySavedAtDesc
                : Comparator.<FavoriteEntity>comparingInt(f -> deadlineGroup(policies.get(f.getPolicyId()), now))
                        .thenComparing(f -> deadlineKey(policies.get(f.getPolicyId()), now))
                        .thenComparing(bySavedAtDesc);

        List<FavoriteEntity> pageFavorites = favorites.stream()
                .sorted(order)
                .skip((long) safePage * safeSize)
                .limit(safeSize)
                .toList();
        Map<Long, MatchSummaries.Summary> matches = matchSummaries.of(memberId,
                pageFavorites.stream().map(FavoriteEntity::getPolicyId).toList());
        String memberRegion = pageFavorites.isEmpty() ? null
                : memberProfileReader.read(memberId).map(MemberProfile::sigunguCode).orElse(null);
        List<FavoriteItem> items = pageFavorites.stream()
                .map(f -> toItem(f, policies.get(f.getPolicyId()), matches.get(f.getPolicyId()), memberRegion, now))
                .toList();
        return new ListPage(new FavoriteList(items), PageMeta.of(safePage, safeSize, favorites.size()));
    }

    @Override
    public FavoriteSaveResponse save(Long memberId, Long policyId) {
        memberRepository.lock(memberId);
        Policy policy = policyRepository.getById(policyId);
        if (favoriteRepository.findByMemberIdAndPolicyId(memberId, policyId).isEmpty()) {
            favoriteRepository.save(FavoriteEntity.create(memberId, policyId, policy.getName(), policy.getUpdatedAt()));
        }
        FavoriteAlertPlanner.Plan plan = FavoriteAlertPlanner.plan(
                policy.getApplyStartAt(), policy.getApplyEndAt(), policy.isApplyAlwaysOpen(),
                settingService.get(memberId), KstTime.now());
        return new FavoriteSaveResponse(policyId, true, plan.alerts(), plan.skippedReason());
    }

    @Override
    public void remove(Long memberId, Long policyId) {
        favoriteRepository.deleteByMemberIdAndPolicyId(memberId, policyId);
    }

    @Override
    @Transactional(readOnly = true)
    public Set<Long> favoritePolicyIds(Long memberId, Collection<Long> policyIds) {
        if (memberId == null || policyIds == null || policyIds.isEmpty()) {
            return Set.of();
        }
        return new HashSet<>(favoriteRepository.findPolicyIds(memberId, policyIds));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> policyIds(Long memberId) {
        return favoriteRepository.findAllPolicyIds(memberId);
    }

    @Override
    @Transactional(readOnly = true)
    public long count(Long memberId) {
        return favoriteRepository.countByMemberId(memberId);
    }

    /** 0: 마감 전(마감일 있음), 1: 상시·마감일 없음, 2: 마감 지남, 3: 제공 중단(정책 없음). */
    private static int deadlineGroup(Policy policy, LocalDateTime now) {
        if (policy == null) {
            return 3;
        }
        LocalDateTime end = policy.getApplyEndAt();
        if (policy.isApplyAlwaysOpen() || end == null) {
            return 1;
        }
        return end.isBefore(now) ? 2 : 0;
    }

    /** 같은 묶음 안 순서: 마감 전은 마감 빠른 순, 마감 지남은 최근 마감 순. 나머지는 저장순에 맡긴다. */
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

    private static FavoriteItem toItem(FavoriteEntity favorite, Policy policy, MatchSummaries.Summary match,
                                       String memberRegion, LocalDateTime now) {
        LocalDate today = now.toLocalDate();
        OffsetDateTime savedAt = KstTime.of(favorite.getSavedAt());
        if (policy == null) {
            PolicyCard card = new PolicyCard(favorite.getPolicyId(), favorite.getPolicyName(), null, null, null,
                    null, null, null, null, false, null, null, null, true, false, null, null);
            return new FavoriteItem(card, savedAt, false, false);
        }
        Integer dDay = dDay(policy, today);
        PolicyCard card = new PolicyCard(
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
                true,
                favorite.isChangedSince(policy.getUpdatedAt()),
                sourceInfo(policy),
                isClosed(policy, match, now) ? ReapplyGuide.closed(policy.getSourceUrl()) : null);
        return new FavoriteItem(card, savedAt, outOfRegion(policy.getTargetRegions(), memberRegion), true);
    }

    /** 출처(DAT-02): 수집한 정책만. 운영자 직접 입력·수집 전 정책은 null. */
    public static SourceInfo sourceInfo(Policy policy) {
        if (policy.getSource() == null) {
            return null;
        }
        return new SourceInfo(policy.getSource().name(), policy.getSource().getDisplayName(),
                policy.getSourceModifiedAt() == null ? null : policy.getSourceModifiedAt().toLocalDate(), null, null);
    }

    /**
     * 대상 지역 밖인지. 정책 지역이 없으면 전국, 2자리는 시·도 전역, 5자리는 시·군·구이고 쉼표로 여럿일 수 있다.
     * 옛 코드(광주 29·전남 46)는 지금 코드로 바꿔 비교한다. 회원 거주 지역을 모르거나, 시·도(구가 있는 시는 시)까지만 알아
     * 가를 수 없으면 판단하지 않는다(false). 자격 판정(ELG-01)의 거주 지역 조건이 미충족일 때와 같다.
     */
    static boolean outOfRegion(String policyRegions, String memberRegion) {
        List<String> targets = PolicyRegions.normalizeAll(policyRegions);
        String mine = PolicyRegions.normalize(memberRegion);
        return mine != null && !targets.isEmpty()
                && targets.stream().noneMatch(target -> PolicyRegions.overlaps(target, mine));
    }

    /** 신청이 끝났는지: 판정이 '신청 기간 종료'이거나 마감 시각이 지났으면. 상시 신청은 아님. */
    private static boolean isClosed(Policy policy, MatchSummaries.Summary match, LocalDateTime now) {
        if (match != null && match.status() == MatchStatus.CLOSED) {
            return true;
        }
        LocalDateTime end = ApplyEnd.effective(policy.getApplyEndAt());
        return !policy.isApplyAlwaysOpen() && end != null && end.isBefore(now);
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
