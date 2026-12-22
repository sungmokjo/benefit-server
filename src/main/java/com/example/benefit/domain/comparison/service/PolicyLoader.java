package com.example.benefit.domain.comparison.service;

import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import com.example.benefit.common.error.ApiException;
import com.example.benefit.common.error.ErrorCode;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class PolicyLoader {

    private final PolicyRepository policyRepository;

    /** 요청 순서대로. 하나라도 없으면 404. */
    List<Policy> loadInOrder(List<Long> policyIds) {
        Map<Long, Policy> byId = policyRepository.findByIdIn(policyIds).stream()
                .collect(Collectors.toMap(Policy::getId, Function.identity()));
        if (byId.size() != policyIds.size()) {
            throw new ApiException(ErrorCode.POLICY_NOT_FOUND);
        }
        return policyIds.stream().map(byId::get).toList();
    }

    /** 정책 ID별 이름. */
    Map<Long, String> names(Collection<Long> policyIds) {
        if (policyIds.isEmpty()) {
            return Map.of();
        }
        return policyRepository.findByIdIn(policyIds).stream().collect(Collectors.toMap(Policy::getId, Policy::getName));
    }
}
