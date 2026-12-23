package com.example.benefit.domain.applicationguide.service;

import static com.example.benefit.common.time.KoreanTime.toOffset;

import com.example.benefit.common.time.ApplyEnd;
import com.example.benefit.domain.applicationguide.dto.ApplicationGuideResponse;
import com.example.benefit.domain.applicationguide.dto.ApplicationGuideResponse.Agency;
import com.example.benefit.domain.applicationguide.dto.ApplicationGuideResponse.GeneralOrderExample;
import com.example.benefit.domain.applicationguide.dto.ApplicationGuideResponse.NextAction;
import com.example.benefit.domain.applicationguide.dto.ApplicationGuideResponse.NextStep;
import com.example.benefit.domain.applicationguide.dto.ApplicationGuideResponse.OfficialSite;
import com.example.benefit.domain.applicationguide.dto.ApplicationGuideResponse.Schedule;
import com.example.benefit.domain.applicationguide.dto.ApplicationGuideResponse.Step;
import com.example.benefit.domain.applicationguide.dto.ApplicationGuideResponse.Steps;
import com.example.benefit.domain.applicationguide.entity.AfterApplyStep;
import com.example.benefit.domain.applicationguide.entity.ApplicationGuide;
import com.example.benefit.domain.applicationguide.entity.ApplicationStep;
import com.example.benefit.domain.applicationguide.entity.PolicySchedule;
import com.example.benefit.domain.applicationguide.repository.ApplicationGuideRepository;
import com.example.benefit.domain.applicationguide.repository.PolicyScheduleRepository;
import com.example.benefit.domain.applicationguide.repository.RegionalAgencyRepository;
import com.example.benefit.domain.eligibility.repository.EligibilityRuleRepository;
import com.example.benefit.domain.eligibility.service.EligibilityEngine;
import com.example.benefit.domain.eligibility.service.EligibilityEngine.Judgment;
import com.example.benefit.domain.eligibility.service.MemberPolicyJudge;
import com.example.benefit.domain.eligibility.service.MemberPolicyJudge.MemberContext;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.profile.service.MemberProfileReader;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ApplicationGuideService {

    static final String NOTICE_CHECK_OFFICIAL = "공식 공고 확인 필요";
    static final String ALWAYS_OPEN_TEXT = "상시 신청";
    static final int MAX_NEXT_STEPS = 3;

    private final PolicyRepository policyRepository;
    private final ApplicationGuideRepository guideRepository;
    private final PolicyScheduleRepository scheduleRepository;
    private final RegionalAgencyRepository regionalAgencyRepository;
    private final MemberProfileReader memberProfileReader;
    private final OfficialSiteDomainPolicy domainPolicy;
    private final MemberPolicyJudge judge;
    private final EligibilityEngine engine;
    private final EligibilityRuleRepository ruleRepository;
    private final Clock clock;

    public ApplicationGuideResponse getGuide(Long policyId, Long memberId) {
        Policy policy = policyRepository.getById(policyId);
        ApplicationGuide guide = guideRepository.findByPolicyId(policyId)
                .orElseGet(() -> ApplicationGuide.forPolicy(policyId))
                .withCollected(policy);

        boolean published = guide.hasPublishedSteps();
        String rawApplyMethod = published ? null : blankToNull(guide.getRawApplyMethod());
        List<PolicySchedule> scheduleRows = scheduleRepository.findByPolicyIdOrderBySortOrderAscIdAsc(policyId);
        Agency agency = agency(policy, guide, memberId);

        return new ApplicationGuideResponse(
                policyId,
                guide.getOnlineAvailable(),
                guide.getOfflineAvailable(),
                officialSite(guide),
                agency,
                schedules(policy, scheduleRows),
                steps(guide, published),
                rawApplyMethod,
                published ? guide.getAfterApplySteps().stream().map(AfterApplyStep::content).toList() : List.of(),
                published ? null : GeneralOrderExample.DEFAULT,
                !published && rawApplyMethod == null ? NOTICE_CHECK_OFFICIAL : null,
                nextAction(policy, guide, published, scheduleRows, agency, memberId));
    }

    private OfficialSite officialSite(ApplicationGuide guide) {
        if (OfficialSiteDomainPolicy.httpHostOf(guide.getApplyUrl()) == null) {
            return null;
        }
        String homepage = guide.getAgencyHomepageUrl();
        return new OfficialSite(
                guide.getApplyUrl(),
                domainPolicy.isAllowed(guide.getApplyUrl()),
                guide.getApplyUrlHealthy(),
                toOffset(guide.getApplyUrlCheckedAt()),
                OfficialSiteDomainPolicy.httpHostOf(homepage) == null ? null : homepage);
    }

    private Agency agency(Policy policy, ApplicationGuide guide, Long memberId) {
        if (guide.choosesAgencyByRegion() && memberId != null) {
            Optional<Agency> regional = memberProfileReader.read(memberId)
                    .map(MemberProfile::sigunguCode)
                    .flatMap(code -> regionalAgencyRepository
                            .findByAgencyTypeAndSigunguCode(guide.getRegionalAgencyType(), code))
                    .map(agency -> new Agency(agency.getName(), agency.getContact(), agency.getAddress(), true));
            if (regional.isPresent()) {
                return regional.get();
            }
        }
        String name = guide.getAgencyName() != null ? guide.getAgencyName() : policy.getOrganization();
        return new Agency(name, guide.getAgencyContact(), null, false);
    }

    private List<Schedule> schedules(Policy policy, List<PolicySchedule> rows) {
        if (!rows.isEmpty()) {
            return rows.stream()
                    .map(row -> new Schedule(row.getScheduleType(), row.getLabel(), toOffset(row.getStartAt()),
                            toOffset(ApplyEnd.effective(row.getEndAt())), null, row.getSourceUrl()))
                    .toList();
        }
        boolean hasPeriod = policy.getApplyStartAt() != null || policy.getApplyEndAt() != null
                || policy.isApplyAlwaysOpen() || blankToNull(policy.getApplyPeriodText()) != null;
        if (!hasPeriod) {
            return List.of();
        }
        String text = policy.isApplyAlwaysOpen() ? ALWAYS_OPEN_TEXT : blankToNull(policy.getApplyPeriodText());
        return List.of(new Schedule("APPLY", "신청", toOffset(policy.getApplyStartAt()),
                toOffset(ApplyEnd.effective(policy.getApplyEndAt())), text, policy.getSourceUrl()));
    }

    private static Steps steps(ApplicationGuide guide, boolean published) {
        if (!published) {
            return new Steps(false, List.of());
        }
        List<ApplicationStep> steps = guide.getSteps();
        List<Step> items = IntStream.range(0, steps.size())
                .mapToObj(i -> new Step(i + 1, steps.get(i).content(), steps.get(i).sourceUrl()))
                .toList();
        return new Steps(true, items);
    }

    /**
     * 다음 할 일. 단계는 마감이 남은 일정(마감 순), 시작 전 일정, 상시 신청 중 해당하는 것과 신청 후 첫 과정을 최대 3개.
     * 요약은 로그인 회원이면 지금 프로필로 다시 판정한 상태(저장하지 않는다)로, 아니면 일정으로 만든다.
     */
    private NextAction nextAction(Policy policy, ApplicationGuide guide, boolean published, List<PolicySchedule> rows,
                                  Agency agency, Long memberId) {
        LocalDateTime now = LocalDateTime.now(clock);
        List<Period> periods = rows.isEmpty()
                ? (policy.getApplyStartAt() == null && policy.getApplyEndAt() == null ? List.of()
                        : List.of(new Period("신청", policy.getApplyStartAt(), policy.getApplyEndAt())))
                : rows.stream().map(row -> new Period(row.getLabel(), row.getStartAt(), row.getEndAt())).toList();
        List<Period> open = periods.stream()
                .filter(period -> period.end() != null && period.end().isAfter(now))
                .sorted(Comparator.comparing(Period::end))
                .toList();
        String where = agency == null ? null : agency.name();

        List<NextStep> steps = new ArrayList<>();
        for (Period period : open) {
            String title = period.start() != null && period.start().isAfter(now)
                    ? NextActionText.from(period.start()) + " " + period.label() + " 시작 · " + NextActionText.until(period.end())
                    : NextActionText.until(period.end()) + " " + period.label();
            steps.add(new NextStep(title, steps.isEmpty() ? where : null));
        }
        boolean alwaysOpen = rows.isEmpty() && policy.isApplyAlwaysOpen();
        if (steps.isEmpty() && alwaysOpen) {
            steps.add(new NextStep("상시 신청", where));
        }
        if (published && !guide.getAfterApplySteps().isEmpty()) {
            steps.add(new NextStep(guide.getAfterApplySteps().getFirst().content(), null));
        }
        List<NextStep> shown = steps.size() > MAX_NEXT_STEPS ? steps.subList(0, MAX_NEXT_STEPS) : steps;
        return new NextAction(nextActionTitle(policy, memberId, now, open, periods, alwaysOpen), List.copyOf(shown));
    }

    private String nextActionTitle(Policy policy, Long memberId, LocalDateTime now, List<Period> open, List<Period> periods,
                                   boolean alwaysOpen) {
        if (memberId != null) {
            MemberContext context = judge.context(memberId);
            Judgment judgment = engine.judge(policy, ruleRepository.findApproved(policy.getId()), context.profile(),
                    context.duplicateRestrictedPolicyIds().contains(policy.getId()), now);
            if (judgment.judged()) {
                return NextActionText.byStatus(judgment);
            }
        }
        if (!open.isEmpty()) {
            Period first = open.getFirst();
            return first.start() != null && first.start().isAfter(now)
                    ? NextActionText.from(first.start()) + " 신청할 수 있어요"
                    : NextActionText.until(first.end()) + " 신청할 수 있어요";
        }
        if (alwaysOpen) {
            return "언제든 신청할 수 있어요";
        }
        return periods.isEmpty() ? NextActionText.PERIOD_UNKNOWN : "이번 신청 기간은 끝났어요";
    }

    private record Period(String label, LocalDateTime start, LocalDateTime end) {

        Period {
            end = ApplyEnd.effective(end);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
