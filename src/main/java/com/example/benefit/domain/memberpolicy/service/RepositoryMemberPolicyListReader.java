package com.example.benefit.domain.memberpolicy.service;

import com.example.benefit.common.enums.ApplicationStatus;
import com.example.benefit.favorite.FavoriteRepository;
import com.example.benefit.received.ReceivedBenefitEntity;
import com.example.benefit.received.ReceivedBenefitRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@link MemberPolicyListReader} 구현: 관심 정책(NTF-01)·신청 이력·수령 혜택(MY-01) 저장소를 읽는다.
 * - 신청 중(APPLYING): 신청 이력 PREPARING·APPLIED·UNDER_REVIEW
 * - 수령 중(RECEIVING): 신청 이력 SELECTED·PAID, 수령 혜택(정책 ID가 있는 것. 이름만 적은 것은 receivedNames로 준다)
 * - NOT_SELECTED는 넣지 않는다. 같은 정책은 한 번만, RECEIVING > APPLYING.
 */
@Component
@Transactional(readOnly = true)
class RepositoryMemberPolicyListReader implements MemberPolicyListReader {

    static final Set<ApplicationStatus> APPLYING = MemberApplicationStatusReader.APPLYING;
    static final Set<ApplicationStatus> RECEIVING = MemberApplicationStatusReader.RECEIVING;

    /** 이름마다 모든 정책의 공고와 견주므로 판정이 느려지지 않을 만큼만 쓴다. */
    private static final int MAX_NAMES = 20;

    private final FavoriteRepository favoriteRepository;
    private final MemberApplicationStatusReader applicationReader;
    private final ReceivedBenefitRepository receivedBenefitRepository;

    RepositoryMemberPolicyListReader(FavoriteRepository favoriteRepository, MemberApplicationStatusReader applicationReader,
                                     ReceivedBenefitRepository receivedBenefitRepository) {
        this.favoriteRepository = favoriteRepository;
        this.applicationReader = applicationReader;
        this.receivedBenefitRepository = receivedBenefitRepository;
    }

    @Override
    public List<Long> favoritePolicyIds(Long memberId) {
        return favoriteRepository.findAllPolicyIds(memberId);
    }

    @Override
    public List<TrackedPolicy> trackedPolicies(Long memberId) {
        Map<Long, PolicyOrigin> origins = new LinkedHashMap<>();
        for (ReceivedBenefitEntity received : receivedBenefitRepository.findByMemberIdOrderByReceivedAtDescIdDesc(memberId)) {
            if (received.getPolicyId() != null) {
                origins.put(received.getPolicyId(), PolicyOrigin.RECEIVING);
            }
        }
        for (MemberApplicationStatusReader.PolicyStatus application : applicationReader.findByMemberIdOrderByIdAsc(memberId)) {
            Long policyId = application.getPolicyId();
            if (RECEIVING.contains(application.getStatus())) {
                origins.put(policyId, PolicyOrigin.RECEIVING);
            } else if (APPLYING.contains(application.getStatus())) {
                origins.putIfAbsent(policyId, PolicyOrigin.APPLYING);
            }
        }
        List<TrackedPolicy> tracked = new ArrayList<>();
        origins.forEach((policyId, origin) -> tracked.add(new TrackedPolicy(policyId, origin)));
        return tracked;
    }

    @Override
    public List<String> receivedNames(Long memberId) {
        return receivedBenefitRepository.findByMemberIdOrderByReceivedAtDescIdDesc(memberId).stream()
                .filter(received -> received.getPolicyId() == null && received.getPolicyName() != null && !received.getPolicyName().isBlank())
                .sorted(Comparator.comparing(ReceivedBenefitEntity::getId).reversed()) // 받은 날은 적지 않는 일이 많다
                .map(received -> received.getPolicyName().strip())
                .distinct()
                .limit(MAX_NAMES)
                .toList();
    }
}
