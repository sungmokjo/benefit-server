package com.example.benefit.domain.comparison.service;

import com.example.benefit.domain.comparison.dto.DuplicateAnalysisResponse;
import com.example.benefit.domain.comparison.dto.DuplicateAnalysisResponse.Pair;
import com.example.benefit.domain.comparison.dto.DuplicateAnalysisResponse.PolicyRef;
import com.example.benefit.domain.comparison.dto.DuplicateAnalysisResponse.Target;
import com.example.benefit.domain.comparison.dto.DuplicateAnalysisResponse.Warning;
import com.example.benefit.domain.comparison.repository.ComparisonQueryRepository;
import com.example.benefit.domain.comparison.entity.PolicyRelation;
import com.example.benefit.domain.comparison.entity.RelationStatus;
import com.example.benefit.domain.comparison.entity.RelationType;
import com.example.benefit.domain.memberpolicy.service.MemberPolicyListReader;
import com.example.benefit.domain.memberpolicy.service.PolicyOrigin;
import com.example.benefit.domain.memberpolicy.service.TrackedPolicy;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import com.example.benefit.common.web.IdListParameter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 중복 수혜 분석(DUP-01·02, API-058). 운영자가 근거와 함께 등록·검수한 관계를 보여주고, 없으면 '확인 필요'로 둔다.
 * 관계가 없어도 공고에 중복 제한 문장이 있으면 그 문장을 근거로 준다. 두 정책에 해당하는지는 판단하지 않는다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DuplicateAnalysisService {

    static final int MAX_TARGETS = 20;
    static final String NO_RELATION_MESSAGE = "등록된 제한 정보 없음 — 각 공고에서 확인 필요";
    private static final String LIMIT_IN_SOURCE_MESSAGE = " 공고에 중복 제한 내용이 있어요. 함께 받을 수 있는지 확인해 주세요.";
    static final String NOT_ALLOWED_WARNING = "중복 불가 관계가 있어요. 비교해서 하나를 고르세요.";

    private final PolicyLoader policyLoader;
    private final ComparisonQueryRepository queryRepository;
    private final MemberPolicyListReader memberPolicyListReader;

    /** policyIds가 없으면 수령 중·신청 중·관심 정책 전체. */
    public DuplicateAnalysisResponse analyze(Long memberId, String rawPolicyIds) {
        Map<Long, PolicyOrigin> origins = origins(memberId);
        List<Long> policyIds = IdListParameter.parse(rawPolicyIds, "policyIds", MAX_TARGETS);
        if (policyIds.isEmpty()) {
            policyIds = origins.keySet().stream().limit(MAX_TARGETS).toList();
        }
        if (policyIds.size() <= 1) {
            throw new ApiException(ErrorCode.NOT_ENOUGH_POLICIES);
        }
        List<Policy> policies = policyLoader.loadInOrder(policyIds);
        Map<String, PolicyRelation> relations = queryRepository.findVisibleRelations(policyIds).stream()
                .collect(Collectors.toMap(relation -> key(relation.getPolicyAId(), relation.getPolicyBId()), Function.identity()));

        List<Target> targets = policies.stream().map(policy -> new Target(policy.getId(), policy.getName(), origins.get(policy.getId()))).toList();
        Map<Long, String> limits = policies.stream().collect(Collectors.toMap(Policy::getId,
                policy -> String.join(" / ", DuplicateLimitSentences.find(policy))));
        List<Pair> pairs = new ArrayList<>();
        List<Warning> warnings = new ArrayList<>();
        for (int i = 0; i < policies.size(); i++) {
            for (int j = i + 1; j < policies.size(); j++) {
                PolicyRef a = ref(policies.get(i));
                PolicyRef b = ref(policies.get(j));
                PolicyRelation relation = relations.get(key(a.policyId(), b.policyId()));
                if (relation == null) {
                    pairs.add(unregistered(policies.get(i), policies.get(j), limits));
                    continue;
                }
                pairs.add(new Pair(a, b, relation.getRelationType(), relation.getRelationStatus(),
                        relation.getMessage() != null ? relation.getMessage() : ComparisonService.relationLabel(relation.getRelationType()),
                        relation.getConditionText(), relation.getEvidenceExcerpt(), relation.getEvidenceUrl(), relation.getEvidenceDate()));
                if (relation.getRelationType() == RelationType.NOT_ALLOWED && relation.getRelationStatus() == RelationStatus.ACTIVE) {
                    warnings.add(new Warning(a, b, NOT_ALLOWED_WARNING,
                            "/api/v1/me/comparisons?policyIds=" + a.policyId() + "," + b.policyId()));
                }
            }
        }
        return new DuplicateAnalysisResponse(targets, pairs, warnings);
    }

    /**
     * 등록된 관계가 없는 쌍. 공고에 중복 제한 문장이 있으면 근거로 붙인다.
     * 두 공고에 다 있으면 근거에 정책 이름을 붙이고, 원문이 둘이라 근거 주소는 비운다.
     */
    private static Pair unregistered(Policy a, Policy b, Map<Long, String> limits) {
        String limitOfA = limits.get(a.getId());
        String limitOfB = limits.get(b.getId());
        if (limitOfA.isEmpty() && limitOfB.isEmpty()) {
            return new Pair(ref(a), ref(b), null, null, NO_RELATION_MESSAGE, null, null, null, null);
        }
        if (!limitOfA.isEmpty() && !limitOfB.isEmpty()) {
            return new Pair(ref(a), ref(b), null, null, "두 정책의" + LIMIT_IN_SOURCE_MESSAGE, null,
                    a.getName() + ": " + limitOfA + " / " + b.getName() + ": " + limitOfB, null, null);
        }
        Policy limited = limitOfA.isEmpty() ? b : a;
        return new Pair(ref(a), ref(b), null, null, limited.getName() + LIMIT_IN_SOURCE_MESSAGE, null,
                limits.get(limited.getId()), limited.getSourceUrl(), null);
    }

    /** 같은 정책이 여럿에 걸리면 수령 중 > 신청 중 > 관심. 순서는 수령·신청 정책 먼저, 그다음 관심 정책. */
    private Map<Long, PolicyOrigin> origins(Long memberId) {
        Map<Long, PolicyOrigin> origins = new LinkedHashMap<>();
        List<TrackedPolicy> tracked = memberPolicyListReader.trackedPolicies(memberId);
        tracked.stream().filter(policy -> policy.origin() == PolicyOrigin.RECEIVING)
                .forEach(policy -> origins.putIfAbsent(policy.policyId(), PolicyOrigin.RECEIVING));
        tracked.stream().filter(policy -> policy.origin() == PolicyOrigin.APPLYING)
                .forEach(policy -> origins.putIfAbsent(policy.policyId(), PolicyOrigin.APPLYING));
        memberPolicyListReader.favoritePolicyIds(memberId)
                .forEach(policyId -> origins.putIfAbsent(policyId, PolicyOrigin.FAVORITE));
        return origins;
    }

    private static PolicyRef ref(Policy policy) {
        return new PolicyRef(policy.getId(), policy.getName());
    }

    private static String key(Long first, Long second) {
        return Math.min(first, second) + ":" + Math.max(first, second);
    }
}
