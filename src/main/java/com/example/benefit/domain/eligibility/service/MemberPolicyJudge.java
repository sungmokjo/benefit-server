package com.example.benefit.domain.eligibility.service;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.domain.comparison.service.DuplicateLimits;
import com.example.benefit.domain.consent.service.ConsentedProfileReader;
import com.example.benefit.domain.eligibility.dto.EligibilityReason;
import com.example.benefit.domain.eligibility.entity.ConditionType;
import com.example.benefit.domain.eligibility.entity.EligibilityChange;
import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.entity.PolicyMatch;
import com.example.benefit.domain.eligibility.entity.RuleResult;
import com.example.benefit.domain.eligibility.repository.EligibilityChangeRepository;
import com.example.benefit.domain.eligibility.repository.EligibilityQueryRepository;
import com.example.benefit.domain.eligibility.repository.EligibilityRuleRepository;
import com.example.benefit.domain.eligibility.repository.PolicyMatchRepository;
import com.example.benefit.domain.eligibility.service.EligibilityEngine.Judgment;
import com.example.benefit.domain.memberpolicy.service.MemberPolicyListReader;
import com.example.benefit.domain.memberpolicy.service.TrackedPolicy;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.domain.profile.dto.MemberProfile;
import com.example.benefit.followup.AskableFields;
import jakarta.persistence.EntityManager;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * 회원 정보를 모아 정책을 판정하고 결과를 user_policy_match에 남긴다(상세 조회·판정 작업 공용).
 * 회원 정보는 동의한 항목만 쓴다({@link ConsentedProfileReader}).
 * 이전 판정과 상태가 달라졌으면 변경 이력(eligibility_changes)도 남긴다. 검수된 규칙이 없어 판정하지 않은
 * 결과(NOT_JUDGED)와의 차이, 아직 모르는 상태({@link #UNDECIDED})끼리의 차이는 회원에게 알릴 변화가 아니라서 이력에 남기지 않는다.
 */
@Component
@RequiredArgsConstructor
public class MemberPolicyJudge {

    private static final MemberProfile EMPTY_PROFILE = new MemberProfile(null, Map.of());
    /** 확인할 조건이 남아 맞는지 아직 모르는 상태. */
    private static final Set<MatchStatus> UNDECIDED = Set.of(MatchStatus.NEEDS_INFO, MatchStatus.NOTICE_CHECK, MatchStatus.DUPLICATE_CHECK);
    /** 변경 이력에 남기는 이유 문장의 최대 길이. */
    static final int REASON_MAX_LENGTH = 500;

    private final ConsentedProfileReader profileReader;
    private final MemberPolicyListReader memberPolicyListReader;
    private final EligibilityQueryRepository queryRepository;
    private final EligibilityEngine engine;
    private final PolicyRepository policyRepository;
    private final EligibilityRuleRepository ruleRepository;
    private final PolicyMatchRepository matchRepository;
    private final EligibilityChangeRepository changeRepository;
    private final EntityManager entityManager;
    private final JsonMapper jsonMapper;
    private final AskableFields askableFields;

    /** 판정에 쓸 회원 정보를 지금 값으로 모은다. DB를 여러 번 읽으므로, 정책이 여럿이면 한 번 모아 정책들에 함께 쓴다. */
    public MemberContext context(Long memberId) {
        MemberProfile profile = profileReader.read(memberId).orElse(EMPTY_PROFILE);
        return new MemberContext(memberId, profile, duplicateLimits(memberId), askableFields.of(memberId));
    }

    /** 수령·신청 중인 정책, 이름만 적은 받은 지원과의 중복 수혜 제한. 등록된 관계와 공고 문장을 본다. */
    private DuplicateLimits duplicateLimits(Long memberId) {
        List<Long> tracked = memberPolicyListReader.trackedPolicies(memberId).stream().map(TrackedPolicy::policyId).distinct().toList();
        List<String> names = memberPolicyListReader.receivedNames(memberId);
        if (tracked.isEmpty()) {
            return DuplicateLimits.of(List.of(), names, Set.of(), Set.of());
        }
        List<Policy> policies = policyRepository.findByIdIn(tracked).stream()
                .sorted(Comparator.comparingInt(policy -> tracked.indexOf(policy.getId())))
                .toList();
        return DuplicateLimits.of(policies, names, queryRepository.findRestrictedPartners(tracked), queryRepository.findAllowedPairs(tracked));
    }

    /**
     * 정책들을 판정해 결과를 남긴다(판정 작업).
     *
     * @param trigger 다시 판정한 계기(변경 이력에 남긴다)
     */
    @Transactional
    public void judgeAndSave(MemberContext context, List<Long> policyIds, LocalDateTime now, String trigger) {
        Map<Long, List<EligibilityRule>> rules = ruleRepository.findApproved(policyIds);
        Map<Long, PolicyMatch> matches = matches(context.memberId(), policyIds);
        for (Policy policy : policyRepository.findByIdIn(policyIds)) {
            Judgment judgment = kept(judge(context, policy, rules.getOrDefault(policy.getId(), List.of()), now));
            PolicyMatch match = matches.get(policy.getId());
            if (match != null) {
                rejudge(match, judgment, now, trigger);
            } else {
                entityManager.persist(PolicyMatch.of(context.memberId(), policy.getId(), judgment.status(),
                        jsonMapper.writeValueAsString(judgment.reasons()), judgment.missingFields(), judgment.ruleVersion(),
                        judgment.ruleRecheck(), now));
            }
        }
    }

    /**
     * 이미 있는 판정 결과만 지금 규칙으로 고친다(규칙이 바뀐 정책). 결과가 없는 회원에게는 만들지 않는다.
     *
     * @param rules 정책 ID → 승인된 규칙
     */
    @Transactional
    public void refresh(MemberContext context, List<Policy> policies, Map<Long, List<EligibilityRule>> rules,
                        LocalDateTime now, String trigger) {
        Map<Long, PolicyMatch> matches = matches(context.memberId(), policies.stream().map(Policy::getId).toList());
        for (Policy policy : policies) {
            PolicyMatch match = matches.get(policy.getId());
            if (match != null) {
                rejudge(match, kept(judge(context, policy, rules.getOrDefault(policy.getId(), List.of()), now)), now, trigger);
            }
        }
    }

    /**
     * 정책 하나를 지금 정보로 판정한다(상세 조회). 판정해 둔 결과가 있으면 이 결과로 바꾸고, 없으면 남기지 않는다:
     * 결과가 한 건이라도 있으면 모든 정책을 판정한 회원으로 다루기 때문에, 첫 결과는 판정 작업이 한꺼번에 남긴다.
     */
    @Transactional
    public Judgment judgeAndRefresh(MemberContext context, Policy policy, LocalDateTime now, String trigger) {
        Judgment judgment = judge(context, policy, ruleRepository.findApproved(policy.getId()), now);
        matchRepository.findByMemberIdAndPolicyId(context.memberId(), policy.getId())
                .ifPresent(match -> rejudge(match, kept(judgment), now, trigger));
        return judgment;
    }

    /**
     * 판정 결과로 남길 것. 사는 지역이 달라 대상이 아닌 정책은 지역 조건만 남긴다: 회원마다 수천 건이라 나머지 조건까지 남기면
     * 너무 크고, 규칙 버전을 남기면 '조건이 맞지 않는 정책' 목록이 다른 지역 정책으로 찬다
     * ({@link PolicyMatchRepository#findExcludedPolicyIds}). 상세 조회는 모든 조건을 다시 계산해 보여준다.
     */
    static Judgment kept(Judgment judgment) {
        return judgment.reasons().stream()
                .filter(reason -> ResidenceCondition.CONDITION_NAME.equals(reason.conditionName())
                        && reason.conditionType() == ConditionType.CORE && reason.result() == RuleResult.FAIL)
                .findFirst()
                .map(residence -> new Judgment(judgment.status(), List.of(residence), null, false))
                .orElse(judgment);
    }

    private Map<Long, PolicyMatch> matches(Long memberId, List<Long> policyIds) {
        return matchRepository.findByMemberIdAndPolicyIdIn(memberId, policyIds).stream()
                .collect(Collectors.toMap(PolicyMatch::getPolicyId, Function.identity()));
    }

    private Judgment judge(MemberContext context, Policy policy, List<EligibilityRule> rules, LocalDateTime now) {
        return engine.judge(policy, rules, context, now);
    }

    private void rejudge(PolicyMatch match, Judgment judgment, LocalDateTime now, String trigger) {
        MatchStatus previous = match.getStatus();
        // 규칙 버전이 없는 '대상 아님'은 사는 지역만 달라 빠진 정책이다. 규칙이 생겨 일부 조건 미충족이 되어도 회원에게 새 소식이
        // 아니고, 규칙을 한꺼번에 넣으면 수백 건이라 진짜 변화가 최근 목록에서 밀려난다
        boolean stillElsewhere = RuleRejudger.RULES_UPDATED.equals(trigger) && previous == MatchStatus.NOT_ELIGIBLE
                && match.getRuleVersion() == null && judgment.status() == MatchStatus.PARTIAL;
        // 남은 조건을 회원에게 물을지 공고에서 볼지(중복 수혜 포함)만 달라진 것이다. 질문 하나에 답하거나 신청 하나를 적을 때마다
        // 수십 건씩 생겨 역시 진짜 변화를 밀어낸다
        boolean stillUndecided = UNDECIDED.contains(previous) && UNDECIDED.contains(judgment.status());
        match.rejudge(judgment.status(), jsonMapper.writeValueAsString(judgment.reasons()), judgment.missingFields(),
                judgment.ruleVersion(), judgment.ruleRecheck(), now);
        if (previous != MatchStatus.NOT_JUDGED && judgment.judged() && previous != judgment.status() && !stillElsewhere
                && !stillUndecided) {
            changeRepository.save(EligibilityChange.of(match.getMemberId(), match.getPolicyId(), previous, judgment.status(),
                    changeReason(judgment), trigger, now));
        }
    }

    /**
     * 바뀐 상태를 만든 조건 문장. 조건 때문에 정해지는 상태에만 붙인다:
     * 대상 아님은 미충족 핵심 조건(없으면 미충족 조건), 일부 조건 미충족은 미충족 조건,
     * 추가 정보 확인 필요·공고 확인 필요·중복 수혜 제한 확인 필요는 확인 필요 조건.
     * 모집 예정·신청 기간 종료·신청 가능성 높음 등은 상태 자체가 이유라 null.
     */
    static String changeReason(Judgment judgment) {
        List<Predicate<EligibilityReason>> causes = switch (judgment.status()) {
            case NOT_ELIGIBLE -> List.of(
                    reason -> reason.result() == RuleResult.FAIL && reason.conditionType() == ConditionType.CORE,
                    reason -> reason.result() == RuleResult.FAIL);
            case PARTIAL -> List.of(reason -> reason.result() == RuleResult.FAIL);
            case NEEDS_INFO, NOTICE_CHECK, DUPLICATE_CHECK -> List.of(reason -> reason.result() == RuleResult.UNKNOWN);
            default -> List.of();
        };
        return causes.stream()
                .flatMap(cause -> judgment.reasons().stream().filter(cause))
                .map(EligibilityReason::sentence)
                .filter(Objects::nonNull)
                .findFirst()
                .map(sentence -> sentence.length() > REASON_MAX_LENGTH ? sentence.substring(0, REASON_MAX_LENGTH) : sentence)
                .orElse(null);
    }

    /**
     * 판정에 쓰는 회원 정보.
     *
     * @param duplicateLimits 수령·신청 중인 정책과 함께 받지 못할 수 있는 정책을 찾는 것
     * @param askableFields   지금 회원에게 물을 수 있는 프로필 항목({@link AskableFields})
     */
    public record MemberContext(Long memberId, MemberProfile profile, DuplicateLimits duplicateLimits, Set<String> askableFields) {
    }
}
