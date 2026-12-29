package com.example.benefit.domain.comparison.service;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.text.Josa;
import com.example.benefit.common.time.ApplyEnd;
import com.example.benefit.common.time.KoreanTime;
import com.example.benefit.common.web.IdListParameter;
import com.example.benefit.domain.comparison.dto.ComparisonResponse.PolicyRef;
import com.example.benefit.domain.comparison.dto.ComparisonResponse.Row;
import com.example.benefit.domain.comparison.dto.ComparisonResponse.Value;
import com.example.benefit.domain.comparison.dto.ComparisonResponse;
import com.example.benefit.domain.comparison.entity.PolicyRelation;
import com.example.benefit.domain.comparison.entity.RelationType;
import com.example.benefit.domain.applicationguide.entity.ApplicationGuide;
import com.example.benefit.domain.applicationguide.repository.ApplicationGuideRepository;
import com.example.benefit.domain.applicationguide.service.OfficialSiteNames;
import com.example.benefit.domain.comparison.repository.ComparisonQueryRepository.DocumentItem;
import com.example.benefit.domain.comparison.repository.ComparisonQueryRepository.IncomeCriterion;
import com.example.benefit.domain.comparison.repository.ComparisonQueryRepository;
import com.example.benefit.domain.document.entity.DocumentRequirement;
import com.example.benefit.domain.document.parser.DocumentNames;
import com.example.benefit.domain.eligibility.entity.EligibilityRule;
import com.example.benefit.domain.eligibility.entity.GroupLogic;
import com.example.benefit.domain.eligibility.entity.RuleResult;
import com.example.benefit.domain.eligibility.repository.EligibilityRuleRepository;
import com.example.benefit.domain.eligibility.service.ConditionEvaluator;
import com.example.benefit.domain.eligibility.service.EligibilityEngine;
import com.example.benefit.domain.eligibility.service.EligibilityEngine.Judgment;
import com.example.benefit.domain.eligibility.service.MemberPolicyJudge;
import com.example.benefit.domain.eligibility.service.MemberPolicyJudge.MemberContext;
import com.example.benefit.domain.income.dto.IncomeCheckResult;
import com.example.benefit.domain.income.dto.PolicyIncomeComparisonResponse;
import com.example.benefit.domain.income.service.PolicyIncomeComparisonService;
import com.example.benefit.domain.memberpolicy.service.MemberPolicyListReader;
import com.example.benefit.domain.memberpolicy.service.TrackedPolicy;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.profile.dto.MemberProfile;
import java.text.DecimalFormat;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관심 정책 비교표(CMP-01, API-057). 원문 값을 나란히 놓기만 하고 추천하지 않는다.
 * 행은 혜택 비교 화면 순서(지원 내용·신청 기간·나이·소득 기준·필요 서류·신청 방법·중복 수혜)이고,
 * 나이·소득 기준·중복 수혜 칸에는 내 상황 기준 결과(충족 / 확인 필요)를 붙인다. 1~4개를 비교한다.
 * 금액은 정액·같은 유형·같은 주기일 때만 비교 문장을 만든다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ComparisonService {

    static final int MIN_POLICIES = 1;
    static final int MAX_POLICIES = 4;
    static final String NEEDS_SOURCE = "원문 확인 필요";
    static final String NO_RESTRICTION = "등록된 제한 정보 없음";
    static final String LIMIT_IN_SOURCE = "공고에 적힌 중복 제한: ";
    static final String NO_INCOME_LIMIT = "소득 기준 없음";
    static final String PERIOD_UNKNOWN = "모집 공고 확인 필요";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy.M.d(E)", Locale.KOREAN);
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

    private final PolicyLoader policyLoader;
    private final ComparisonQueryRepository queryRepository;
    private final ApplicationGuideRepository guideRepository;
    private final MemberPolicyListReader memberPolicyListReader;
    private final MemberPolicyJudge judge;
    private final EligibilityEngine engine;
    private final EligibilityRuleRepository ruleRepository;
    private final PolicyIncomeComparisonService incomeComparisonService;
    private final Clock clock;

    public ComparisonResponse compare(Long memberId, String rawPolicyIds) {
        List<Long> policyIds = IdListParameter.parse(rawPolicyIds, "policyIds", 100);
        if (policyIds.size() < MIN_POLICIES || policyIds.size() > MAX_POLICIES) {
            throw new ApiException(ErrorCode.POLICY_SELECTION_OUT_OF_RANGE);
        }
        if (!new HashSet<>(memberPolicyListReader.favoritePolicyIds(memberId)).containsAll(policyIds)) {
            throw new ApiException(ErrorCode.NOT_IN_FAVORITES);
        }
        List<Policy> policies = policyLoader.loadInOrder(policyIds);
        LocalDateTime now = LocalDateTime.now(clock);
        MemberContext context = judge.context(memberId);
        Map<Long, List<EligibilityRule>> rules = new LinkedHashMap<>();
        policyIds.forEach(policyId -> rules.put(policyId, ruleRepository.findApproved(policyId)));

        Map<Long, List<String>> income = queryRepository.findIncomeCriteria(policyIds).stream()
                .collect(Collectors.groupingBy(IncomeCriterion::policyId,
                        Collectors.mapping(IncomeCriterion::criterionText, Collectors.toList())));
        Map<Long, List<IncomeCheckResult>> incomeChecks = incomeComparisonService
                .compare(memberId, policyIds.stream().map(String::valueOf).collect(Collectors.joining(","))).items().stream()
                .collect(Collectors.groupingBy(PolicyIncomeComparisonResponse.Item::policyId,
                        Collectors.mapping(PolicyIncomeComparisonResponse.Item::result, Collectors.toList())));
        Map<Long, List<DocumentItem>> documents = queryRepository.findDocuments(policyIds).stream()
                .collect(Collectors.groupingBy(DocumentItem::policyId));
        Map<Long, ApplicationGuide> guides = guideRepository.findByPolicyIdIn(policyIds).stream()
                .collect(Collectors.toMap(ApplicationGuide::getPolicyId, Function.identity()));
        List<PolicyRelation> relations = queryRepository.findVisibleRelationsOf(policyIds);
        Map<Long, String> names = policyLoader.names(relations.stream()
                .flatMap(relation -> Stream.of(relation.getPolicyAId(), relation.getPolicyBId()))
                .collect(Collectors.toSet()));
        List<Long> mine = memberPolicyListReader.trackedPolicies(memberId).stream()
                .map(TrackedPolicy::policyId)
                .distinct()
                .toList();

        boolean amountsComparable = amountsComparable(policies);
        Long largestAmount = amountsComparable ? policies.stream().map(Policy::getAmountValue).max(Long::compare).orElse(null) : null;
        boolean amountsDiffer = amountsComparable && policies.stream().map(Policy::getAmountValue).distinct().count() > 1;
        Optional<LocalDateTime> soonestDeadline = policies.stream()
                .map(policy -> openDeadline(policy, now))
                .flatMap(Optional::stream)
                .min(Comparator.naturalOrder());

        List<Row> rows = List.of(
                row("AMOUNT", "지원 금액", policies, policy -> new Value(policy.getId(), textOr(policy.getAmountText()),
                        amountStructured(policy), amountsDiffer && Objects.equals(policy.getAmountValue(), largestAmount), null)),
                row("SUPPORT_PERIOD", "지원 기간", policies,
                        policy -> new Value(policy.getId(), textOr(policy.getSupportPeriodText()), null, false, null)),
                row("ELIGIBILITY", "지원 자격", policies,
                        policy -> new Value(policy.getId(), textOr(policy.getTargetText()), null, false, null)),
                row("INCOME_CONDITION", "소득 기준", policies, policy -> incomeValue(policy.getId(),
                        income.getOrDefault(policy.getId(), List.of()), incomeChecks.getOrDefault(policy.getId(), List.of()),
                        rules.get(policy.getId()), context.profile(), now.toLocalDate())),
                row("APPLY_PERIOD", "신청 기간", policies, policy -> applyPeriod(policy, now, soonestDeadline)),
                row("DOCUMENTS", "필요 서류", policies,
                        policy -> documentsValue(policy.getId(), documents.getOrDefault(policy.getId(), List.of()))),
                row("DUPLICATE", "중복 수혜", policies,
                        policy -> duplicateValue(policy, relations, names, policyIds, mine, context.duplicateLimits().of(policy))),
                row("APPLY_METHOD", "신청 방법", policies,
                        policy -> applyMethodValue(policy, guides.get(policy.getId()))));

        return new ComparisonResponse(
                policies.stream().map(policy -> policyRef(policy, rules.get(policy.getId()), context, now)).toList(),
                rows, factSentences(policies, now, amountsComparable, amountsDiffer), notices(policies));
    }

    /** 열 머리: 정책 이름·기관과, 지금 프로필로 다시 판정한 상태(저장하지 않는다). */
    private PolicyRef policyRef(Policy policy, List<EligibilityRule> rules, MemberContext context, LocalDateTime now) {
        Judgment judgment = engine.judge(policy, rules, context, now);
        return new PolicyRef(policy.getId(), policy.getName(), policy.getOrganization(), judgment.status(),
                judgment.status().label());
    }

    private static Row row(String item, String label, List<Policy> policies, Function<Policy, Value> value) {
        return new Row(item, label, policies.stream().map(value).toList());
    }

    /**
     * 검수된 소득 조건들의 기준 문구(같은 문구는 한 번)와 내 결과를 합친 칸. 소득 조건이 다른 조건과 OR로 묶였으면
     * 다른 조건으로도 통과할 수 있으므로 그 묶음 전체의 결과를 본다.
     */
    private Value ruleValue(Long policyId, List<EligibilityRule> incomeRules, List<EligibilityRule> rules,
                            MemberProfile profile, LocalDate today) {
        String text = incomeRules.stream().map(EligibilityRule::getCriterionText).filter(Objects::nonNull).map(String::strip)
                .filter(criterion -> !criterion.isEmpty()).distinct().collect(Collectors.joining(" / "));
        Set<Integer> groups = incomeRules.stream().map(EligibilityRule::getGroupNo).collect(Collectors.toSet());
        RuleResult result = engine.combine(rules.stream()
                .filter(rule -> incomeRules.contains(rule)
                        || (rule.getGroupLogic() == GroupLogic.OR && groups.contains(rule.getGroupNo())))
                .toList(), profile, today);
        return new Value(policyId, text.isEmpty() ? NEEDS_SOURCE : text, null, false, result);
    }

    /**
     * 소득 기준: 등록된 소득 기준이 있으면 그 기준과 내 소득 대조 결과(API-033과 같은 계산).
     * 없으면 검수된 조건으로 본다. 소득 조건이 있으면 그 기준과 내 결과, 검수된 조건은 있는데 소득 조건이 없으면
     * '소득 기준 없음'(충족), 검수된 조건이 하나도 없으면 원문 확인 필요(결과 없음).
     */
    private Value incomeValue(Long policyId, List<String> criteria, List<IncomeCheckResult> checks,
                              List<EligibilityRule> rules, MemberProfile profile, LocalDate today) {
        if (!criteria.isEmpty()) {
            return new Value(policyId, String.join(" / ", criteria), null, false,
                    combine(checks.stream().map(ComparisonService::toRuleResult).toList()));
        }
        if (rules.isEmpty()) {
            return new Value(policyId, NEEDS_SOURCE, null, false, null);
        }
        List<EligibilityRule> incomeRules = rules.stream()
                .filter(rule -> ConditionEvaluator.INCOME_FIELDS.contains(rule.getProfileField()))
                .toList();
        if (incomeRules.isEmpty()) {
            return new Value(policyId, NO_INCOME_LIMIT, null, false, RuleResult.PASS);
        }
        return ruleValue(policyId, incomeRules, rules, profile, today);
    }

    /** 소득 대조 결과를 조건 결과로. default를 두지 않아 소득 결과에 새 값이 생기면 컴파일에서 드러난다. */
    static RuleResult toRuleResult(IncomeCheckResult check) {
        return switch (check) {
            case PASS -> RuleResult.PASS;
            case FAIL -> RuleResult.FAIL;
            case UNKNOWN -> RuleResult.UNKNOWN;
        };
    }

    /** 하나라도 미충족이면 미충족, 그다음 확인 필요가 있으면 확인 필요, 모두 충족이면 충족. */
    static RuleResult combine(List<RuleResult> results) {
        if (results.isEmpty()) {
            return null;
        }
        if (results.contains(RuleResult.FAIL)) {
            return RuleResult.FAIL;
        }
        return results.contains(RuleResult.UNKNOWN) ? RuleResult.UNKNOWN : RuleResult.PASS;
    }

    /** 모든 정책이 정액이고 유형·주기가 같을 때만 금액을 비교한다. */
    static boolean amountsComparable(List<Policy> policies) {
        return policies.stream().allMatch(policy -> policy.isAmountExact() && policy.getAmountValue() != null
                && policy.getAmountCycle() != null && policy.getPolicyType() != null)
                && policies.stream().map(Policy::getAmountCycle).distinct().count() == 1
                && policies.stream().map(Policy::getPolicyType).distinct().count() == 1;
    }

    private static Map<String, Object> amountStructured(Policy policy) {
        if (policy.getAmountValue() == null) {
            return null;
        }
        Map<String, Object> structured = new LinkedHashMap<>();
        structured.put("value", policy.getAmountValue());
        structured.put("cycle", policy.getAmountCycle());
        structured.put("exact", policy.isAmountExact());
        structured.put("policyType", policy.getPolicyType());
        return structured;
    }

    private Value applyPeriod(Policy policy, LocalDateTime now, Optional<LocalDateTime> soonestDeadline) {
        if (policy.isApplyAlwaysOpen()) {
            return new Value(policy.getId(), "상시", null, false, null);
        }
        String text = policy.getApplyPeriodText() != null && !policy.getApplyPeriodText().isBlank()
                ? policy.getApplyPeriodText().strip()
                : periodText(policy);
        LocalDateTime end = ApplyEnd.effective(policy.getApplyEndAt());
        Map<String, Object> structured = null;
        if (end != null) {
            structured = new LinkedHashMap<>();
            structured.put("startAt", KoreanTime.toOffset(policy.getApplyStartAt()));
            structured.put("endAt", KoreanTime.toOffset(end));
            structured.put("daysLeft", end.isBefore(now) ? null
                    : ChronoUnit.DAYS.between(now.toLocalDate(), end.toLocalDate()));
        }
        boolean soonest = soonestDeadline.isPresent() && soonestDeadline.equals(openDeadline(policy, now));
        return new Value(policy.getId(), text, structured, soonest, null);
    }

    /** "~ 2027.1.14(목)", "2026.12.1(화) ~ 2027.1.7(목) 18:00". 날짜가 없으면 모집 공고 확인 필요. */
    static String periodText(Policy policy) {
        if (policy.getApplyStartAt() == null && policy.getApplyEndAt() == null) {
            return PERIOD_UNKNOWN;
        }
        if (policy.getApplyStartAt() == null) {
            return "~ " + dateTime(policy.getApplyEndAt());
        }
        if (policy.getApplyEndAt() == null) {
            return dateTime(policy.getApplyStartAt()) + " ~";
        }
        return policy.getApplyStartAt().format(DATE) + " ~ " + dateTime(policy.getApplyEndAt());
    }

    /** 날짜(요일), 자정이나 하루 끝(23:59)이 아니면 시각까지. */
    private static String dateTime(LocalDateTime at) {
        LocalTime time = at.toLocalTime();
        boolean wholeDay = time.equals(LocalTime.MIDNIGHT) || (time.getHour() == 23 && time.getMinute() == 59);
        return at.format(DATE) + (wholeDay ? "" : " " + at.format(TIME));
    }

    private static Optional<LocalDateTime> openDeadline(Policy policy, LocalDateTime now) {
        LocalDateTime end = ApplyEnd.effective(policy.getApplyEndAt());
        if (policy.isApplyAlwaysOpen() || end == null || end.isBefore(now)) {
            return Optional.empty();
        }
        return Optional.of(end);
    }

    /**
     * 필요 서류: "5종 (임대차계약서 등)". 조건부 서류가 있으면 "2~4종"처럼 필수 개수부터 조건부까지 더한 개수까지.
     * 등록된 서류가 없으면 원문 확인 필요.
     */
    private static Value documentsValue(Long policyId, List<DocumentItem> items) {
        // '그 밖의 서류'는 서류 하나가 아니라 원문에 더 적힌 서류를 모은 것이라 세지 않고 따로 붙인다
        List<DocumentItem> documents = items.stream().filter(item -> !DocumentNames.OTHER.equals(item.name())).toList();
        boolean others = documents.size() < items.size();
        List<String> required = documents.stream().filter(item -> item.requirement() == DocumentRequirement.REQUIRED)
                .map(DocumentItem::name).toList();
        long conditional = documents.stream().filter(item -> item.requirement() == DocumentRequirement.CONDITIONAL).count();
        long max = required.size() + conditional;
        if (documents.isEmpty() || max == 0 && others) {
            return new Value(policyId, NEEDS_SOURCE, null, false, null);
        }
        String text;
        if (max == 0) {
            text = "필수 서류 없음";
        } else if (conditional > 0) {
            text = required.size() + "~" + max + "종";
        } else {
            text = max + "종 (" + required.getFirst() + (max > 1 ? " 등)" : ")");
        }
        Map<String, Object> structured = new LinkedHashMap<>();
        structured.put("requiredCount", required.size());
        structured.put("conditionalCount", conditional);
        structured.put("totalCount", documents.size());
        return new Value(policyId, others ? text + " + " + DocumentNames.OTHER : text, structured, false, null);
    }

    /**
     * 중복 수혜: 등록된 관계를 상대 정책 이름으로 쓴다("국가장학금과 함께 받을 수 있음", "지자체 교통비 지원과 중복 확인 필요").
     * 비교하는 정책·내 목록(관심·신청·수령)의 정책과는 모든 관계를, 그 밖의 정책과는 제한(불가·차감·조건부·확인 필요)만
     * 비교하는 정책, 내 목록, 그 밖의 정책 순으로 쓴다. '함께 받을 수 있음' 말고 다른 관계가 있으면 확인 필요(화면의 '?'와 경고).
     * 비교하는 정책 가운데 관계가 등록되지 않은 정책이 있으면 공고에 적힌 중복 제한 문장을 그대로 붙이고 확인 필요로 둔다.
     * 받고 있거나 신청한 정책과의 제한을 공고에서 찾았으면({@code found}, 열 머리의 상태와 같은 근거) 그 문장을 빠뜨리지 않는다.
     * 관계도 문장도 없으면 결과 없음.
     *
     * @param compared 비교하는 정책(비교 순서)
     * @param mine     내 목록의 정책(목록 순서)
     * @param found    받고 있거나 신청한 정책과의 중복 제한
     */
    private static Value duplicateValue(Policy policy, List<PolicyRelation> relations, Map<Long, String> names,
                                        List<Long> compared, List<Long> mine, Optional<DuplicateLimits.Found> found) {
        Long policyId = policy.getId();
        List<PolicyRelation> shown = relations.stream()
                .filter(relation -> partnerOf(relation, policyId) != null)
                .filter(relation -> relation.getRelationType() != RelationType.ALLOWED
                        || compared.contains(partnerOf(relation, policyId)) || mine.contains(partnerOf(relation, policyId)))
                .sorted(Comparator.comparingInt(relation -> partnerOrder(partnerOf(relation, policyId), compared, mine)))
                .toList();
        List<Long> partners = shown.stream().map(relation -> partnerOf(relation, policyId)).toList();
        boolean allRegistered = !shown.isEmpty()
                && compared.stream().allMatch(id -> id.equals(policyId) || partners.contains(id));
        List<String> limits = new ArrayList<>(allRegistered ? List.of() : DuplicateLimitSentences.find(policy));
        // 관계가 등록된 정책과의 이야기는 상대 이름으로 이미 쓴다
        Optional<DuplicateLimits.Found> tracked = found.filter(limit -> limit.sentence() != null
                && partners.stream().noneMatch(partner -> limit.trackedName().equals(names.get(partner))));
        tracked.filter(limit -> !limit.inTrackedNotice() && !limits.contains(limit.sentence()))
                .ifPresent(limit -> limits.addFirst(limit.sentence()));
        Optional<DuplicateLimits.Found> inTrackedNotice = tracked.filter(DuplicateLimits.Found::inTrackedNotice);
        if (shown.isEmpty() && limits.isEmpty() && inTrackedNotice.isEmpty()) {
            return new Value(policyId, NO_RESTRICTION, null, false, null);
        }
        List<String> parts = new ArrayList<>();
        boolean needsCheck = !limits.isEmpty() || inTrackedNotice.isPresent();
        boolean notAllowed = false;
        for (PolicyRelation relation : shown) {
            parts.add(Josa.gwaWa(names.get(partnerOf(relation, policyId))) + " " + relationPhrase(relation.getRelationType()));
            needsCheck |= relation.getRelationType() != RelationType.ALLOWED;
            notAllowed |= relation.getRelationType() == RelationType.NOT_ALLOWED;
        }
        if (!limits.isEmpty()) {
            parts.add(LIMIT_IN_SOURCE + String.join(" / ", limits));
        }
        inTrackedNotice.ifPresent(limit -> parts.add("받고 있거나 신청한 " + limit.trackedName() + " " + LIMIT_IN_SOURCE + limit.sentence()));
        return new Value(policyId, String.join(" / ", parts), null, notAllowed, needsCheck ? RuleResult.UNKNOWN : null);
    }

    /** 관계에서 정책의 상대. 정책이 들어 있지 않은 관계면 null. */
    private static Long partnerOf(PolicyRelation relation, Long policyId) {
        return relation.getPolicyAId().equals(policyId) ? relation.getPolicyBId()
                : relation.getPolicyBId().equals(policyId) ? relation.getPolicyAId() : null;
    }

    /** 상대 정책을 쓰는 순서: 비교하는 정책, 내 목록, 그 밖의 정책(관계 등록 순). */
    private static int partnerOrder(Long partner, List<Long> compared, List<Long> mine) {
        int index = compared.indexOf(partner);
        if (index >= 0) {
            return index;
        }
        index = mine.indexOf(partner);
        return index >= 0 ? compared.size() + index : Integer.MAX_VALUE;
    }

    static String relationLabel(RelationType type) {
        return switch (type) {
            case ALLOWED -> "함께 받을 수 있음";
            case NOT_ALLOWED -> "중복 불가";
            case AMOUNT_REDUCED -> "함께 받으면 금액 감액";
            case CONDITIONAL -> "조건부 가능";
            case NEEDS_CHECK -> "확인 필요";
        };
    }

    /** "○○과(와) " 뒤에 붙는 관계 문구. */
    private static String relationPhrase(RelationType type) {
        return switch (type) {
            case ALLOWED -> "함께 받을 수 있음";
            case NOT_ALLOWED -> "중복 불가";
            case AMOUNT_REDUCED -> "함께 받으면 금액 감액";
            case CONDITIONAL -> "조건부로 함께 받을 수 있음";
            case NEEDS_CHECK -> "중복 확인 필요";
        };
    }

    /**
     * 신청 방법. 운영자가 온라인·방문 여부를 등록했으면 "복지로 온라인·방문", 아니면 신청 방법 원문(수집한 값 포함),
     * 원문도 없이 수집한 신청 링크만 있으면 "한국장학재단 온라인". 빈 값은 정책 상세의 신청 안내(API-041)와 같은 규칙으로 채운다.
     * 사이트 이름은 온라인 신청 링크가 알려진 신청 사이트일 때만 붙인다.
     *
     * @param registered 등록된 신청 안내. 없으면 null
     */
    private static Value applyMethodValue(Policy policy, ApplicationGuide registered) {
        boolean channelsRegistered = registered != null && (Boolean.TRUE.equals(registered.getOnlineAvailable())
                || Boolean.TRUE.equals(registered.getOfflineAvailable()));
        ApplicationGuide guide = (registered == null ? ApplicationGuide.forPolicy(policy.getId()) : registered)
                .withCollected(policy);
        boolean online = Boolean.TRUE.equals(guide.getOnlineAvailable());
        boolean offline = Boolean.TRUE.equals(guide.getOfflineAvailable());
        String siteName = online ? OfficialSiteNames.of(guide.getApplyUrl()).orElse(null) : null;
        String channels = online && offline ? "온라인·방문" : online ? "온라인" : offline ? "방문" : null;
        String text = channels == null ? NEEDS_SOURCE : siteName == null ? channels : siteName + " " + channels;
        if (!channelsRegistered && guide.getRawApplyMethod() != null && !guide.getRawApplyMethod().isBlank()) {
            text = guide.getRawApplyMethod().strip();
        }
        if (guide.getOnlineAvailable() == null && guide.getOfflineAvailable() == null) {
            return new Value(policy.getId(), text, null, false, null);
        }
        Map<String, Object> structured = new LinkedHashMap<>();
        structured.put("online", guide.getOnlineAvailable());
        structured.put("offline", guide.getOfflineAvailable());
        structured.put("siteName", siteName);
        return new Value(policy.getId(), text, structured, false, null);
    }

    private static List<String> factSentences(List<Policy> policies, LocalDateTime now, boolean amountsComparable,
                                              boolean amountsDiffer) {
        List<String> sentences = new ArrayList<>();
        LocalDate today = now.toLocalDate();
        for (Policy policy : policies) {
            openDeadline(policy, now).ifPresent(end -> {
                long days = ChronoUnit.DAYS.between(today, end.toLocalDate());
                sentences.add(days == 0
                        ? Josa.eunNeun(policy.getName()) + " 오늘 신청이 끝나요."
                        : Josa.eunNeun(policy.getName()) + " " + days + "일 뒤 신청이 끝나요.");
            });
        }
        if (amountsComparable && amountsDiffer) {
            List<Policy> byAmount = policies.stream().sorted(Comparator.comparing(Policy::getAmountValue).reversed()).toList();
            Policy largest = byAmount.getFirst();
            Policy next = byAmount.get(1);
            String cycle = largest.getAmountCycle().getLabel();
            sentences.add(Josa.eunNeun(largest.getName()) + " " + next.getName() + "보다 " + cycle + " "
                    + won(largest.getAmountValue() - next.getAmountValue()) + " 더 많아요.");
        }
        return sentences;
    }

    private static List<String> notices(List<Policy> policies) {
        List<String> notices = new ArrayList<>();
        if (policies.stream().map(Policy::getPolicyType).filter(Objects::nonNull).distinct().count() > 1) {
            notices.add("지원 유형(현금·바우처·대출 등)이 달라 금액을 그대로 비교하기 어려워요.");
        }
        if (policies.stream().map(Policy::getAmountCycle).filter(Objects::nonNull).distinct().count() > 1) {
            notices.add("지급 주기(월·연·1회)가 달라 금액을 비교하지 않았어요.");
        }
        if (policies.stream().anyMatch(policy -> policy.getAmountValue() != null && !policy.isAmountExact())) {
            notices.add("'최대' 금액은 실제 받는 금액과 다를 수 있어요.");
        }
        return notices;
    }

    private static String won(long amount) {
        if (amount % 10_000 == 0) {
            return new DecimalFormat("#,###").format(amount / 10_000) + "만 원";
        }
        return new DecimalFormat("#,##0").format(amount) + "원";
    }

    private static String textOr(String text) {
        return text == null || text.isBlank() ? NEEDS_SOURCE : text.strip();
    }
}
