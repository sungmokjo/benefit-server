package com.example.benefit.domain.comparison.service;

import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.text.Josa;
import com.example.benefit.common.time.KoreanTime;
import com.example.benefit.common.web.IdListParameter;
import com.example.benefit.domain.comparison.dto.ComparisonResponse.PolicyRef;
import com.example.benefit.domain.comparison.dto.ComparisonResponse.Row;
import com.example.benefit.domain.comparison.dto.ComparisonResponse.Value;
import com.example.benefit.domain.comparison.dto.ComparisonResponse;
import com.example.benefit.domain.comparison.entity.PolicyRelation;
import com.example.benefit.domain.comparison.entity.RelationType;
import com.example.benefit.domain.comparison.repository.ComparisonQueryRepository.ApplyMethod;
import com.example.benefit.domain.comparison.repository.ComparisonQueryRepository.DocumentItem;
import com.example.benefit.domain.comparison.repository.ComparisonQueryRepository.IncomeCriterion;
import com.example.benefit.domain.comparison.repository.ComparisonQueryRepository;
import com.example.benefit.domain.document.entity.DocumentRequirement;
import com.example.benefit.domain.memberpolicy.service.MemberPolicyListReader;
import com.example.benefit.domain.policy.entity.Policy;
import java.text.DecimalFormat;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관심 정책 비교표(CMP-01, API-057). 원문 값을 나란히 놓기만 하고 추천하지 않는다.
 * 금액은 정액·같은 유형·같은 주기일 때만 비교 문장을 만든다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ComparisonService {

    static final int MIN_POLICIES = 2;
    static final int MAX_POLICIES = 4;
    static final String NEEDS_SOURCE = "원문 확인 필요";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy.M.d");

    private final PolicyLoader policyLoader;
    private final ComparisonQueryRepository queryRepository;
    private final MemberPolicyListReader memberPolicyListReader;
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

        Map<Long, List<String>> income = queryRepository.findIncomeCriteria(policyIds).stream()
                .collect(Collectors.groupingBy(IncomeCriterion::policyId,
                        Collectors.mapping(IncomeCriterion::criterionText, Collectors.toList())));
        Map<Long, List<DocumentItem>> documents = queryRepository.findDocuments(policyIds).stream()
                .collect(Collectors.groupingBy(DocumentItem::policyId));
        Map<Long, ApplyMethod> applyMethods = queryRepository.findApplyMethods(policyIds).stream()
                .collect(Collectors.toMap(ApplyMethod::policyId, Function.identity()));
        List<PolicyRelation> relations = queryRepository.findVisibleRelations(policyIds);
        Map<Long, String> names = policies.stream().collect(Collectors.toMap(Policy::getId, Policy::getName));

        boolean amountsComparable = amountsComparable(policies);
        Long largestAmount = amountsComparable ? policies.stream().map(Policy::getAmountValue).max(Long::compare).orElse(null) : null;
        boolean amountsDiffer = amountsComparable && policies.stream().map(Policy::getAmountValue).distinct().count() > 1;
        Optional<LocalDateTime> soonestDeadline = policies.stream()
                .map(policy -> openDeadline(policy, now))
                .flatMap(Optional::stream)
                .min(Comparator.naturalOrder());

        List<Row> rows = List.of(
                row("AMOUNT", "지원 금액", policies, policy -> new Value(policy.getId(), textOr(policy.getAmountText()),
                        amountStructured(policy), amountsDiffer && Objects.equals(policy.getAmountValue(), largestAmount))),
                row("SUPPORT_PERIOD", "지원 기간", policies,
                        policy -> new Value(policy.getId(), textOr(policy.getSupportPeriodText()), null, false)),
                row("ELIGIBILITY", "지원 대상", policies,
                        policy -> new Value(policy.getId(), textOr(policy.getTargetText()), null, false)),
                row("INCOME_CONDITION", "소득 조건", policies, policy -> {
                    List<String> criteria = income.getOrDefault(policy.getId(), List.of());
                    return new Value(policy.getId(), criteria.isEmpty() ? "등록된 소득 기준 없음" : String.join(" / ", criteria), null, false);
                }),
                row("APPLY_PERIOD", "신청 기간", policies, policy -> applyPeriod(policy, now, soonestDeadline)),
                row("DOCUMENTS", "필요 서류", policies, policy -> documentsValue(policy.getId(), documents.getOrDefault(policy.getId(), List.of()))),
                row("DUPLICATE", "중복 수혜", policies, policy -> duplicateValue(policy.getId(), relations, names)),
                row("APPLY_METHOD", "신청 방법", policies, policy -> applyMethodValue(policy.getId(), applyMethods.get(policy.getId()))));

        return new ComparisonResponse(policies.stream().map(policy -> new PolicyRef(policy.getId(), policy.getName())).toList(),
                rows, factSentences(policies, now, amountsComparable, amountsDiffer), notices(policies));
    }

    private static Row row(String key, String label, List<Policy> policies, Function<Policy, Value> value) {
        return new Row(key, label, policies.stream().map(value).toList());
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
            return new Value(policy.getId(), "상시 신청", null, false);
        }
        String text = policy.getApplyPeriodText() != null && !policy.getApplyPeriodText().isBlank()
                ? policy.getApplyPeriodText().strip()
                : periodText(policy);
        Map<String, Object> structured = null;
        if (policy.getApplyEndAt() != null) {
            structured = new LinkedHashMap<>();
            structured.put("startAt", KoreanTime.toOffset(policy.getApplyStartAt()));
            structured.put("endAt", KoreanTime.toOffset(policy.getApplyEndAt()));
            structured.put("daysLeft", policy.getApplyEndAt().isBefore(now) ? null
                    : ChronoUnit.DAYS.between(now.toLocalDate(), policy.getApplyEndAt().toLocalDate()));
        }
        boolean soonest = soonestDeadline.isPresent() && soonestDeadline.equals(openDeadline(policy, now));
        return new Value(policy.getId(), text, structured, soonest);
    }

    private static String periodText(Policy policy) {
        if (policy.getApplyStartAt() == null && policy.getApplyEndAt() == null) {
            return NEEDS_SOURCE;
        }
        String start = policy.getApplyStartAt() == null ? "" : policy.getApplyStartAt().format(DATE);
        String end = policy.getApplyEndAt() == null ? "" : policy.getApplyEndAt().format(DATE);
        return start + " ~ " + end;
    }

    private static Optional<LocalDateTime> openDeadline(Policy policy, LocalDateTime now) {
        if (policy.isApplyAlwaysOpen() || policy.getApplyEndAt() == null || policy.getApplyEndAt().isBefore(now)) {
            return Optional.empty();
        }
        return Optional.of(policy.getApplyEndAt());
    }

    private static Value documentsValue(Long policyId, List<DocumentItem> documents) {
        if (documents.isEmpty()) {
            return new Value(policyId, NEEDS_SOURCE, null, false);
        }
        List<String> required = documents.stream().filter(item -> item.requirement() == DocumentRequirement.REQUIRED).map(DocumentItem::name).toList();
        long others = documents.size() - required.size();
        String text = required.isEmpty() ? "필수 서류 없음" : "필수 " + required.size() + "개: " + String.join(", ", required);
        if (others > 0) {
            text += " (그 밖에 " + others + "개)";
        }
        Map<String, Object> structured = new LinkedHashMap<>();
        structured.put("requiredCount", required.size());
        structured.put("totalCount", documents.size());
        return new Value(policyId, text, structured, false);
    }

    private static Value duplicateValue(Long policyId, List<PolicyRelation> relations, Map<Long, String> names) {
        List<String> parts = new ArrayList<>();
        for (PolicyRelation relation : relations) {
            Long other = relation.getPolicyAId().equals(policyId) ? relation.getPolicyBId()
                    : relation.getPolicyBId().equals(policyId) ? relation.getPolicyAId() : null;
            if (other == null) {
                continue;
            }
            parts.add(names.get(other) + ": " + relationLabel(relation.getRelationType()));
        }
        return new Value(policyId, parts.isEmpty() ? "등록된 제한 정보 없음 — 각 공고에서 확인 필요" : String.join(" / ", parts), null,
                relations.stream().anyMatch(relation -> relation.getRelationType() == RelationType.NOT_ALLOWED
                        && (relation.getPolicyAId().equals(policyId) || relation.getPolicyBId().equals(policyId))));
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

    private static Value applyMethodValue(Long policyId, ApplyMethod method) {
        if (method == null) {
            return new Value(policyId, NEEDS_SOURCE, null, false);
        }
        boolean online = Boolean.TRUE.equals(method.onlineAvailable());
        boolean offline = Boolean.TRUE.equals(method.offlineAvailable());
        String text = online && offline ? "온라인·방문" : online ? "온라인" : offline ? "방문" : NEEDS_SOURCE;
        Map<String, Object> structured = new LinkedHashMap<>();
        structured.put("online", method.onlineAvailable());
        structured.put("offline", method.offlineAvailable());
        return new Value(policyId, text, structured, false);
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
