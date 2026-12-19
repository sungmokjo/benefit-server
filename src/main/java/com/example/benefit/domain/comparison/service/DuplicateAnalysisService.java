package com.example.benefit.domain.comparison.service;

import com.example.benefit.domain.comparison.dto.DuplicateAnalysisResponse;
import com.example.benefit.domain.comparison.dto.DuplicateAnalysisResponse.Pair;
import com.example.benefit.domain.comparison.dto.DuplicateAnalysisResponse.PolicyRef;
import com.example.benefit.domain.comparison.dto.DuplicateAnalysisResponse.Target;
import com.example.benefit.domain.comparison.dto.DuplicateAnalysisResponse.Warning;
import com.example.benefit.domain.comparison.repository.ComparisonQueryRepository;
import com.example.benefit.domain.comparison.repository.PolicyRelation;
import com.example.benefit.domain.comparison.repository.RelationStatus;
import com.example.benefit.domain.comparison.repository.RelationType;
import com.example.benefit.domain.memberpolicy.service.MemberPolicyListReader;
import com.example.benefit.domain.memberpolicy.service.PolicyOrigin;
import com.example.benefit.domain.memberpolicy.service.TrackedPolicy;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.global.error.BusinessException;
import com.example.benefit.global.error.ErrorCode;
import com.example.benefit.global.web.IdListParameter;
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
 * 중복 수혜 분석(DUP-01·02, API-058). 운영자가 근거와 함께 등록·검수한 관계만 보여주고, 없으면 '확인 필요'로 둔다.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class DuplicateAnalysisService {

    static final int MAX_TARGETS = 20;
    static final String NO_RELATION_MESSAGE = "등록된 제한 정보 없음 — 각 공고에서 확인 필요";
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
            throw new BusinessException(ErrorCode.NOT_ENOUGH_POLICIES);
        }
        List<Policy> policies = policyLoader.loadInOrder(policyIds);
        Map<String, PolicyRelation> relations = queryRepository.findVisibleRelations(policyIds).stream()
                .collect(Collectors.toMap(relation -> key(relation.policyAId(), relation.policyBId()), Function.identity()));

        List<Target> targets = policies.stream().map(policy -> new Target(policy.id(), policy.name(), origins.get(policy.id()))).toList();
        List<Pair> pairs = new ArrayList<>();
        List<Warning> warnings = new ArrayList<>();
        for (int i = 0; i < policies.size(); i++) {
            for (int j = i + 1; j < policies.size(); j++) {
                PolicyRef a = ref(policies.get(i));
                PolicyRef b = ref(policies.get(j));
                PolicyRelation relation = relations.get(key(a.policyId(), b.policyId()));
                if (relation == null) {
                    pairs.add(new Pair(a, b, null, null, NO_RELATION_MESSAGE, null, null, null, null));
                    continue;
                }
                pairs.add(new Pair(a, b, relation.relationType(), relation.relationStatus(),
                        relation.message() != null ? relation.message() : ComparisonService.relationLabel(relation.relationType()),
                        relation.conditionText(), relation.evidenceExcerpt(), relation.evidenceUrl(), relation.evidenceDate()));
                if (relation.relationType() == RelationType.NOT_ALLOWED && relation.relationStatus() == RelationStatus.ACTIVE) {
                    warnings.add(new Warning(a, b, NOT_ALLOWED_WARNING,
                            "/api/v1/me/comparisons?policyIds=" + a.policyId() + "," + b.policyId()));
                }
            }
        }
        return new DuplicateAnalysisResponse(targets, pairs, warnings);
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
        return new PolicyRef(policy.id(), policy.name());
    }

    private static String key(Long first, Long second) {
        return Math.min(first, second) + ":" + Math.max(first, second);
    }
}
