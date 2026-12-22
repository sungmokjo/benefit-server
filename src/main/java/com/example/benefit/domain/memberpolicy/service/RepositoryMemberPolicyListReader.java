package com.example.benefit.domain.memberpolicy.service;

import com.example.benefit.common.enums.ApplicationStatus;
import com.example.benefit.favorite.FavoriteRepository;
import com.example.benefit.received.ReceivedBenefitEntity;
import com.example.benefit.received.ReceivedBenefitRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@link MemberPolicyListReader} 구현: 관심 정책(NTF-01)·신청 이력·수령 혜택(MY-01) 저장소를 읽는다.
 * - 신청 중(APPLYING): 신청 이력 PREPARING·APPLIED·UNDER_REVIEW
 * - 수령 중(RECEIVING): 신청 이력 SELECTED·PAID, 수령 혜택(정책 ID가 있는 것)
 * - NOT_SELECTED는 넣지 않는다. 같은 정책은 한 번만, RECEIVING > APPLYING.
 */
@Component
@Transactional(readOnly = true)
class RepositoryMemberPolicyListReader implements MemberPolicyListReader {

    static final Set<ApplicationStatus> APPLYING =
            EnumSet.of(ApplicationStatus.PREPARING, ApplicationStatus.APPLIED, ApplicationStatus.UNDER_REVIEW);
    static final Set<ApplicationStatus> RECEIVING = EnumSet.of(ApplicationStatus.SELECTED, ApplicationStatus.PAID);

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
}
