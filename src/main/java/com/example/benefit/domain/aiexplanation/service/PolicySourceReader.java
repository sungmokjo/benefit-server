package com.example.benefit.domain.aiexplanation.service;

import com.example.benefit.domain.applicationguide.entity.ApplicationGuide;
import com.example.benefit.domain.applicationguide.repository.ApplicationGuideRepository;
import com.example.benefit.domain.policy.entity.Policy;
import com.example.benefit.domain.policy.repository.PolicyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** AI에 보낼 정책 원문을 모은다. 신청 방법은 신청 안내 화면처럼 운영자가 넣은 것이 먼저고, 없으면 수집한 원문을 쓴다. */
@Component
@RequiredArgsConstructor
class PolicySourceReader {

    private final PolicyRepository policyRepository;
    private final ApplicationGuideRepository guideRepository;

    /** 없는 정책이면 404. */
    PolicySource read(Long policyId) {
        Policy policy = policyRepository.getById(policyId);
        String applyMethod = guideRepository.findByPolicyId(policyId)
                .map(ApplicationGuide::getRawApplyMethod)
                .filter(text -> !text.isBlank())
                .orElse(policy.getApplyMethodText());
        return PolicySource.of(policy, applyMethod);
    }
}
