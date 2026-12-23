package com.example.benefit.domain.applicationguide.service;

import static com.example.benefit.common.time.KoreanTime.toOffset;

import com.example.benefit.domain.applicationguide.dto.ApplicationGuideResponse;
import com.example.benefit.domain.applicationguide.dto.ApplicationGuideResponse.Agency;
import com.example.benefit.domain.applicationguide.dto.ApplicationGuideResponse.GeneralOrderExample;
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
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.domain.profile.service.MemberProfileReader;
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

    private final PolicyRepository policyRepository;
    private final ApplicationGuideRepository guideRepository;
    private final PolicyScheduleRepository scheduleRepository;
    private final RegionalAgencyRepository regionalAgencyRepository;
    private final MemberProfileReader memberProfileReader;
    private final OfficialSiteDomainPolicy domainPolicy;

    public ApplicationGuideResponse getGuide(Long policyId, Long memberId) {
        Policy policy = policyRepository.getById(policyId);
        ApplicationGuide guide = guideRepository.findByPolicyId(policyId)
                .orElseGet(() -> ApplicationGuide.forPolicy(policyId))
                .withCollected(policy);

        boolean published = guide != null && guide.hasPublishedSteps();
        String rawApplyMethod = guide == null || published ? null : blankToNull(guide.getRawApplyMethod());

        return new ApplicationGuideResponse(
                policyId,
                guide == null ? null : guide.getOnlineAvailable(),
                guide == null ? null : guide.getOfflineAvailable(),
                officialSite(guide),
                agency(policy, guide, memberId),
                schedules(policy),
                steps(guide, published),
                rawApplyMethod,
                published ? guide.getAfterApplySteps().stream().map(AfterApplyStep::content).toList() : List.of(),
                published ? null : GeneralOrderExample.DEFAULT,
                !published && rawApplyMethod == null ? NOTICE_CHECK_OFFICIAL : null);
    }

    private OfficialSite officialSite(ApplicationGuide guide) {
        if (guide == null || blankToNull(guide.getApplyUrl()) == null) {
            return null;
        }
        return new OfficialSite(
                guide.getApplyUrl(),
                domainPolicy.isAllowed(guide.getApplyUrl()),
                guide.getApplyUrlHealthy(),
                toOffset(guide.getApplyUrlCheckedAt()),
                guide.getAgencyHomepageUrl());
    }

    private Agency agency(Policy policy, ApplicationGuide guide, Long memberId) {
        if (guide != null && guide.choosesAgencyByRegion() && memberId != null) {
            Optional<Agency> regional = memberProfileReader.read(memberId)
                    .map(MemberProfile::sigunguCode)
                    .flatMap(code -> regionalAgencyRepository
                            .findByAgencyTypeAndSigunguCode(guide.getRegionalAgencyType(), code))
                    .map(agency -> new Agency(agency.getName(), agency.getContact(), agency.getAddress(), true));
            if (regional.isPresent()) {
                return regional.get();
            }
        }
        String name = guide != null && guide.getAgencyName() != null ? guide.getAgencyName() : policy.getOrganization();
        String contact = guide == null ? null : guide.getAgencyContact();
        return new Agency(name, contact, null, false);
    }

    private List<Schedule> schedules(Policy policy) {
        List<PolicySchedule> rows = scheduleRepository.findByPolicyIdOrderBySortOrderAscIdAsc(policy.getId());
        if (!rows.isEmpty()) {
            return rows.stream()
                    .map(row -> new Schedule(row.getScheduleType(), row.getLabel(), toOffset(row.getStartAt()),
                            toOffset(row.getEndAt()), null, row.getSourceUrl()))
                    .toList();
        }
        boolean hasPeriod = policy.getApplyStartAt() != null || policy.getApplyEndAt() != null
                || policy.isApplyAlwaysOpen() || blankToNull(policy.getApplyPeriodText()) != null;
        if (!hasPeriod) {
            return List.of();
        }
        String text = policy.isApplyAlwaysOpen() ? ALWAYS_OPEN_TEXT : blankToNull(policy.getApplyPeriodText());
        return List.of(new Schedule("APPLY", "신청", toOffset(policy.getApplyStartAt()), toOffset(policy.getApplyEndAt()),
                text, policy.getSourceUrl()));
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

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
