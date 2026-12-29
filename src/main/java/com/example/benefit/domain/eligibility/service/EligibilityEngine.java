package com.example.benefit.domain.eligibility.service;

import com.example.benefit.common.enums.MatchStatus;
import com.example.benefit.common.enums.UnknownReason;
import com.example.benefit.common.text.Josa;
import com.example.benefit.common.time.ApplyEnd;
import com.example.benefit.domain.comparison.service.DuplicateLimits;
import com.example.benefit.domain.eligibility.dto.EligibilityReason;
import com.example.benefit.domain.eligibility.entity.ConditionType;
import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.entity.GroupLogic;
import com.example.benefit.domain.eligibility.entity.RuleResult;
import com.example.benefit.domain.eligibility.service.ConditionEvaluator.Evaluation;
import com.example.benefit.domain.eligibility.service.MemberPolicyJudge.MemberContext;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.profile.dto.MemberProfile;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/**
 * 자격 판정 엔진(ELG-01)과 신청 가능성 분류(ELG-02). 규칙 엔진만 쓰며(AI 미사용) 같은 입력이면 항상 같은 결과다.
 * <ul>
 *     <li>같은 그룹 규칙은 AND(FAIL이 있으면 FAIL, 없이 UNKNOWN이 있으면 UNKNOWN) 또는 OR(PASS가 있으면 PASS)로 합성하고,
 *     그룹끼리는 AND로 본다. 그룹에 핵심(CORE) 조건이 하나라도 있으면 그 그룹은 핵심 조건이다.</li>
 *     <li>상태는 ELG-02 순서대로 처음 해당하는 것: 대상 아님 → 모집 예정 → 신청 기간 종료 → 일부 조건 미충족
 *     → 추가 정보 확인 필요 → 중복 수혜 제한 확인 필요 → 공고 확인 필요 → 신청 가능성 높음. 공고에 글로만 있는 조건은 거의
 *     모든 정책에 있어, 중복 수혜 제한을 공고 확인보다 뒤에 두면 알릴 일이 없다.</li>
 *     <li>추가 정보 확인 필요는 회원에게 물을 항목({@link EligibilityReason#missingField})이 근거에 남아 있을 때만이다.</li>
 *     <li>대상 아님이 아닌데 수령·신청 중인 정책과 함께 받지 못할 수 있으면({@link DuplicateLimits}) 근거에 '중복 수혜'(확인 필요)를 붙인다.
 *     상태가 중복 수혜 제한 확인 필요면 그 근거를 맨 앞에 둔다.</li>
 *     <li>신청 기간이 정형화되지 않았으면 기간 조건은 UNKNOWN, 상시면 PASS.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class EligibilityEngine {

    public static final String PERIOD_CONDITION = "신청 기간";
    public static final String DUPLICATE_CONDITION = "중복 수혜";

    private final ConditionEvaluator evaluator;

    /**
     * 검수된 규칙이 없으면 판정하지 않는다. 다만 정책 대상 지역이 내 거주지와 다르면 규칙이 없어도 대상 아님이다
     * ({@link ResidenceCondition}).
     */
    public Judgment judge(Policy policy, List<EligibilityRule> rules, MemberContext context, LocalDateTime now) {
        MemberProfile profile = context.profile();
        Optional<Evaluation> residence = ResidenceCondition.evaluate(policy, rules, profile)
                .map(evaluation -> evaluation.askingOnly(context.askableFields()));
        if (rules.isEmpty() && residence.filter(evaluation -> evaluation.result() == RuleResult.FAIL).isEmpty()) {
            return Judgment.NOT_JUDGED;
        }
        LocalDate today = now.toLocalDate();
        List<EligibilityReason> reasons = new ArrayList<>();
        List<GroupOutcome> outcomes = new ArrayList<>();
        residence.ifPresent(evaluation -> {
            reasons.add(ResidenceCondition.reason(policy, evaluation));
            outcomes.add(new GroupOutcome(ConditionType.CORE, evaluation.result()));
        });
        Map<Integer, List<Evaluated>> groups = new LinkedHashMap<>();
        for (EligibilityRule rule : rules) {
            Evaluation evaluation = evaluator.evaluate(rule, profile, today).askingOnly(context.askableFields());
            groups.computeIfAbsent(rule.getGroupNo(), key -> new ArrayList<>()).add(new Evaluated(rule, evaluation));
        }
        for (List<Evaluated> members : groups.values()) {
            GroupOutcome outcome = compose(members);
            outcomes.add(outcome);
            members.stream().filter(member -> !settledByAnother(member, outcome))
                    .forEach(member -> reasons.add(reason(member.rule(), member.evaluation(), outcome)));
        }
        PeriodState period = PeriodState.of(policy, now);
        periodReason(policy, period, today).ifPresent(reasons::add);
        // 대상이 아니면 함께 받을 수 있는지도 볼 것이 없다. 판정하는 정책의 대부분이라 공고 문장을 찾지 않는 만큼 빨라진다
        Optional<DuplicateLimits.Found> duplicate = failsCore(outcomes) ? Optional.empty() : context.duplicateLimits().of(policy);
        boolean answerable = reasons.stream().anyMatch(reason -> reason.missingField() != null);
        MatchStatus status = classify(outcomes, period, duplicate.isPresent(), answerable);
        duplicate.ifPresent(found ->
                reasons.add(status == MatchStatus.DUPLICATE_CHECK ? 0 : reasons.size(), duplicateReason(found)));
        return new Judgment(
                status,
                List.copyOf(reasons),
                rules.stream().map(EligibilityRule::getRuleVersion).max(Integer::compare).orElse(null),
                rules.stream().anyMatch(EligibilityRule::isRecheckRequired));
    }

    /**
     * OR 그룹의 결과가 다른 조건으로 정해졌는지. 이런 조건은 근거에서 뺀다(충족했으면 충족한 조건만, 아직 모르면 확인할 조건만 남는다):
     * '미충족'으로 보이면 신청할 수 없는 것처럼, '확인 필요'로 보이면 더 확인할 것이 있는 것처럼 읽히고 판정 이유로 잘못 뽑힌다.
     */
    private static boolean settledByAnother(Evaluated member, GroupOutcome outcome) {
        return member.rule().getGroupLogic() == GroupLogic.OR && member.evaluation().result() != outcome.result();
    }

    /** 규칙들을 그룹별로 합치고 그룹끼리는 AND로 본 결과(비교표의 소득 칸). 규칙이 없으면 null */
    public RuleResult combine(List<EligibilityRule> rules, MemberProfile profile, LocalDate today) {
        Map<Integer, List<Evaluated>> groups = new LinkedHashMap<>();
        rules.forEach(rule -> groups.computeIfAbsent(rule.getGroupNo(), key -> new ArrayList<>())
                .add(new Evaluated(rule, evaluator.evaluate(rule, profile, today))));
        List<RuleResult> results = groups.values().stream().map(members -> compose(members).result()).toList();
        if (results.isEmpty()) {
            return null;
        }
        return results.contains(RuleResult.FAIL) ? RuleResult.FAIL
                : results.contains(RuleResult.UNKNOWN) ? RuleResult.UNKNOWN : RuleResult.PASS;
    }

    static GroupOutcome compose(List<Evaluated> members) {
        GroupLogic logic = members.getFirst().rule().getGroupLogic();
        ConditionType type = members.stream().anyMatch(member -> member.rule().getConditionType() == ConditionType.CORE)
                ? ConditionType.CORE : ConditionType.EXTRA;
        Set<RuleResult> results = new LinkedHashSet<>();
        members.forEach(member -> results.add(member.evaluation().result()));
        RuleResult result = logic == GroupLogic.OR
                ? (results.contains(RuleResult.PASS) ? RuleResult.PASS
                        : results.contains(RuleResult.UNKNOWN) ? RuleResult.UNKNOWN : RuleResult.FAIL)
                : (results.contains(RuleResult.FAIL) ? RuleResult.FAIL
                        : results.contains(RuleResult.UNKNOWN) ? RuleResult.UNKNOWN : RuleResult.PASS);
        return new GroupOutcome(type, result);
    }

    /**
     * ELG-02: 위에서부터 평가해 처음 해당하는 상태.
     *
     * @param answerable 회원이 더 입력하면 판단할 수 있는 조건이 남아 있는지
     */
    static MatchStatus classify(List<GroupOutcome> outcomes, PeriodState period, boolean duplicateRestricted,
                                boolean answerable) {
        boolean anyFail = outcomes.stream().anyMatch(outcome -> outcome.result() == RuleResult.FAIL);
        boolean anyUnknown = period == PeriodState.UNSTRUCTURED
                || outcomes.stream().anyMatch(outcome -> outcome.result() == RuleResult.UNKNOWN);
        if (failsCore(outcomes)) {
            return MatchStatus.NOT_ELIGIBLE;
        }
        if (period == PeriodState.UPCOMING) {
            return MatchStatus.UPCOMING;
        }
        if (!anyFail && period == PeriodState.CLOSED) {
            return MatchStatus.CLOSED;
        }
        if (anyFail) {
            // 여기까지 왔으면 핵심 조건에는 FAIL이 없다 → 부가 조건 FAIL
            return MatchStatus.PARTIAL;
        }
        // 공고에 글로만 있는 조건·신청 기간은 무엇을 입력해도 풀리지 않는다. 더 물어볼 것이 있을 때만 추가 정보를 청한다
        if (anyUnknown && answerable) {
            return MatchStatus.NEEDS_INFO;
        }
        if (duplicateRestricted) {
            return MatchStatus.DUPLICATE_CHECK;
        }
        return anyUnknown ? MatchStatus.NOTICE_CHECK : MatchStatus.LIKELY;
    }

    private static boolean failsCore(List<GroupOutcome> outcomes) {
        return outcomes.stream().anyMatch(outcome -> outcome.type() == ConditionType.CORE && outcome.result() == RuleResult.FAIL);
    }

    /** 그룹이 이미 미충족이면 남은 조건에 답해도 판정이 달라지지 않으므로 묻지 않는다. */
    private static EligibilityReason reason(EligibilityRule rule, Evaluation evaluation, GroupOutcome outcome) {
        return new EligibilityReason(rule.getConditionName(), rule.getConditionType(), evaluation.result(),
                evaluation.unknownReason(), evaluation.myValueSummary(), rule.getCriterionText(),
                sentence(rule.getConditionName(), rule.getCriterionText(), evaluation),
                rule.getSourceExcerpt(), rule.getSourceUrl(),
                outcome.result() == RuleResult.UNKNOWN ? evaluation.missingField() : null);
    }

    /** 근거 문장. '받을 수 있어요', '대상입니다' 같은 확정 표현은 쓰지 않는다. */
    static String sentence(String conditionName, String criterionText, Evaluation evaluation) {
        if (evaluation.result() == RuleResult.UNKNOWN) {
            String explanation = evaluation.explanation() != null
                    ? evaluation.explanation() : defaultExplanation(evaluation.unknownReason());
            return "[확인 필요] " + conditionName + ": " + explanation;
        }
        String tag = evaluation.result() == RuleResult.PASS ? "[충족] " : "[미충족] ";
        String myValue = evaluation.myValueSummary() == null ? "" : ": " + evaluation.myValueSummary();
        return tag + conditionName + myValue + " — 기준 '" + criterionText + "'";
    }

    private static String defaultExplanation(UnknownReason reason) {
        return switch (reason) {
            case U1_NO_USER_VALUE -> "정보가 없어 판단할 수 없어요. 내 정보에 입력하면 다시 확인해요.";
            case U2_RANGE_BOUNDARY -> "입력하신 구간이 기준선에 걸쳐 있어 판단할 수 없어요. 정확한 금액을 입력하면 다시 확인해요.";
            case U3_UNSTRUCTURED_RULE -> "기준이 정형화되지 않았어요. 공식 공고에서 기준을 확인해 주세요.";
            case U4_BASIS_MISMATCH -> "이 정책은 소득인정액 기준이라 입력하신 월소득으로는 판단할 수 없어요. 복지로 모의계산으로 소득인정액을 확인해 보세요.";
            case U5_REFERENCE_MISSING -> "기준값이 아직 등록되지 않아 판단할 수 없어요. 공식 공고에서 기준 금액을 확인해 주세요.";
        };
    }

    /** 모집 예정·마감은 상태로 보여주므로 근거에는 신청 기간 중·상시(충족)와 비정형(확인 필요)만 넣는다. */
    private static Optional<EligibilityReason> periodReason(Policy policy, PeriodState period, LocalDate today) {
        String myValue = "오늘(" + today + ")";
        return switch (period) {
            case ALWAYS -> Optional.of(periodReason(policy, RuleResult.PASS, null, myValue, "상시 신청",
                    "[충족] " + PERIOD_CONDITION + ": " + myValue + " — 기준 '상시 신청'"));
            case OPEN -> {
                String criterion = periodText(policy);
                yield Optional.of(periodReason(policy, RuleResult.PASS, null, myValue, criterion,
                        "[충족] " + PERIOD_CONDITION + ": " + myValue + " — 기준 '" + criterion + "'"));
            }
            case UNSTRUCTURED -> Optional.of(periodReason(policy, RuleResult.UNKNOWN, UnknownReason.U3_UNSTRUCTURED_RULE, null,
                    policy.getApplyPeriodText() != null ? policy.getApplyPeriodText() : "신청 기간 정보 없음",
                    "[확인 필요] " + PERIOD_CONDITION + ": 신청 기간이 날짜로 정리되지 않았어요. 공식 공고에서 확인해 주세요."));
            case UPCOMING, CLOSED -> Optional.empty();
        };
    }

    /** 근거 문장에서 회원이 받고 있거나 신청한 지원을 적은 부분. 그 지원을 지울 때 이 말이 든 문장을 찾는다. */
    static String duplicateWith(String name) {
        return "받고 있거나 신청한 " + Josa.gwaWa(name) + " 함께";
    }

    /** 중복 수혜 제한: 함께 받을 수 있는지는 기관이 정하므로 확인 필요로 두고, 공고에서 찾은 문장이 있으면 근거로 준다. */
    private static EligibilityReason duplicateReason(DuplicateLimits.Found found) {
        String name = found.trackedName();
        String notice = name == null ? "공식" : found.inTrackedNotice() ? name : "이 정책";
        return new EligibilityReason(DUPLICATE_CONDITION, ConditionType.EXTRA, RuleResult.UNKNOWN, null,
                name == null ? "받고 있거나 신청한 정책 있음" : "받고 있거나 신청한 정책: " + name, "중복 수혜 제한",
                "[확인 필요] " + DUPLICATE_CONDITION + ": " + duplicateWith(name == null ? "정책" : name) + " 받지 못할 수 있어요. " + notice + " 공고에서 중복 수혜 기준을 확인해 주세요.",
                found.sentence(), found.sourceUrl(), null);
    }

    private static EligibilityReason periodReason(Policy policy, RuleResult result, UnknownReason unknownReason,
                                                  String myValue, String criterion, String sentence) {
        return new EligibilityReason(PERIOD_CONDITION, ConditionType.EXTRA, result, unknownReason, myValue, criterion,
                sentence, policy.getApplyPeriodText(), policy.getSourceUrl(), null);
    }

    private static String periodText(Policy policy) {
        String start = policy.getApplyStartAt() == null ? "" : policy.getApplyStartAt().toLocalDate().toString();
        String end = policy.getApplyEndAt() == null ? "" : policy.getApplyEndAt().toLocalDate().toString();
        return (start + " ~ " + end).strip();
    }

    /** 오늘 시각 기준 신청 기간 상태. */
    enum PeriodState {
        OPEN, ALWAYS, UPCOMING, CLOSED, UNSTRUCTURED;

        static PeriodState of(Policy policy, LocalDateTime now) {
            if (policy.isApplyAlwaysOpen()) {
                return ALWAYS;
            }
            if (policy.getApplyStartAt() == null && policy.getApplyEndAt() == null) {
                return policy.isClosedWithoutDate() ? CLOSED : UNSTRUCTURED;
            }
            if (policy.getApplyStartAt() != null && policy.getApplyStartAt().isAfter(now)) {
                return UPCOMING;
            }
            LocalDateTime end = ApplyEnd.effective(policy.getApplyEndAt());
            if (end != null && end.isBefore(now)) {
                return CLOSED;
            }
            return OPEN;
        }
    }

    record Evaluated(EligibilityRule rule, Evaluation evaluation) {
    }

    record GroupOutcome(ConditionType type, RuleResult result) {
    }

    /**
     * 정책 하나의 판정 결과.
     *
     * @param status      판정 상태. 검수된 규칙이 없어 판정하지 않았으면 NOT_JUDGED
     * @param ruleVersion 판정에 쓴 규칙 버전(승인된 규칙 중 가장 높은 값). 규칙이 없으면 null
     * @param ruleRecheck 원문이 바뀌어 재검수 전인 규칙으로 판정했으면 true
     */
    public record Judgment(MatchStatus status, List<EligibilityReason> reasons, Integer ruleVersion, boolean ruleRecheck) {

        /** 검수된 규칙이 없어 판정하지 않음 — "공식 공고 확인 필요". */
        static final Judgment NOT_JUDGED = new Judgment(MatchStatus.NOT_JUDGED, List.of(), null, false);

        public boolean judged() {
            return status != MatchStatus.NOT_JUDGED;
        }

        /** 회원이 답하면 판정이 달라질 수 있는 프로필 항목(근거에 나온 순서, 같은 항목은 한 번). */
        public List<String> missingFields() {
            return reasons.stream().map(EligibilityReason::missingField).filter(Objects::nonNull).distinct().toList();
        }
    }
}
